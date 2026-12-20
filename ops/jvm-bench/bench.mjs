#!/usr/bin/env node
// Bir servisi izole Docker ağında farklı JVM ayarlarıyla çalıştırıp bellek, açılış, CPU, GC ve API süresini karşılaştırır.
// ltz-dev yığınına, gerçek ENV'e ve gerçek veriye dokunmaz. Kullanım ve örnek: ops/ops.md, "JVM ölçümü".

import { execFile, execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { mkdtempSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';
import { parseArgs, promisify } from 'node:util';
import { MAX_BASELINE_DRIFT_PERCENT, changePercent, judge, parseGc, parseMemory, parseVariant, summarize } from './metrics.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../..');
const PEERS = 'http://peers:9000';
const DATABASE_USER = 'ltz_test';
const DATABASE_PASSWORD = 'ltz_test_only';
const READY_TIMEOUT_MS = 180_000;
const IDLE_MS = 20_000;
const SAMPLE_INTERVAL_MS = 3_000;
const MAX_OUTPUT = 64 * 1024 * 1024;
const NO_ENV_FILE = process.platform === 'win32' ? 'NUL' : '/dev/null';
const PEER_SERVICES = ['AUTH', 'USER', 'GAME', 'LIBRARY', 'REVIEW', 'SOCIAL', 'EVENT', 'HARDWARE', 'PERFORMANCE'];
const PROTECTED_PATHS = {
  'performance-service': '/api/v1/performance/sessions',
  'hardware-service': '/api/v1/hardware/profiles',
  'recommendation-service': '/api/v1/recommendation/runs',
  'api-gateway': '/api/v1/library/bench?bytes=10',
};

const run = promisify(execFile);
const docker = async (...args) => (await run('docker', args, { maxBuffer: MAX_OUTPUT })).stdout.trim();
const inContainer = (container, command) => docker('exec', container, 'sh', '-c', command);

function expect(condition, message) {
  if (!condition) throw new Error(`Ön koşul sağlanmadı: ${message}`);
  console.log(`  tamam: ${message}`);
}

class Environment {
  constructor(service, image, jar) {
    Object.assign(this, { service, image, jar, project: `ltz-bench-${randomUUID().slice(0, 8)}`, output: mkdtempSync(join(tmpdir(), 'ltz-bench-')) });
    this.compose = ['compose', '--env-file', NO_ENV_FILE, '-p', this.project, '-f', join(HERE, 'compose.yml')];
    this.container = `${this.project}-service`;
    this.hasDatabase = service !== 'api-gateway';
  }

  async up() {
    await docker(...this.compose, 'up', '-d', '--wait', '--wait-timeout', '90');
    this.peers = `http://${await docker(...this.compose, 'port', 'peers', '9000')}`;
  }

  down() {
    try { execFileSync('docker', ['rm', '-f', this.container], { stdio: 'ignore' }); } catch { /* konteyner hiç başlamadı */ }
    execFileSync('docker', [...this.compose, 'down', '--timeout', '5'], { stdio: 'ignore' });
  }

  /** Veritabanına servislerin kullandığı yoldan, Docker ağı üzerinden ve parolayla bağlanır. */
  sql(statement, password = DATABASE_PASSWORD) {
    return docker('run', '--rm', '--network', `${this.project}_default`, '-e', `PGPASSWORD=${password}`, 'postgres:17-alpine',
      'psql', '-h', 'postgres', '-U', DATABASE_USER, '-d', this.service, '-v', 'ON_ERROR_STOP=1', '-Atc', statement);
  }

  async start({ jvm, docker: limits }) {
    const variables = {
      ...Object.fromEntries(PEER_SERVICES.map((name) => [`${name}_SERVICE_URL`, PEERS])),
      POSTGRES_HOST: 'postgres', POSTGRES_PORT: '5432', POSTGRES_USER: DATABASE_USER, POSTGRES_PASSWORD: DATABASE_PASSWORD,
      [`DB_${this.service.replace('-service', '').toUpperCase()}_NAME`]: this.service,
      AUTH_RECOMMENDATION_SERVICE_CLIENT_SECRET: 'bench-only',
    };
    const started = performance.now();
    await docker('run', '-d', '--name', this.container, '--network', `${this.project}_default`, '-p', '127.0.0.1::8080',
      ...Object.entries(variables).flatMap(([name, value]) => ['-e', `${name}=${value}`]),
      ...limits, ...limits.filter((flag) => flag.startsWith('--memory=')).map((flag) => flag.replace('--memory', '--memory-swap')),
      '--entrypoint', 'java', this.image, ...jvm, '-Xlog:gc:file=/tmp/gc.log:uptime', '-jar', this.jar);
    this.target = `http://${await docker('port', this.container, '8080')}`;
    while (!await this.ready()) {
      if (performance.now() - started > READY_TIMEOUT_MS || !await this.alive()) {
        throw new Error(`Servis hazır olmadı:\n${(await docker('logs', '--tail', '30', this.container))}`);
      }
      await sleep(100);
    }
    return performance.now() - started;
  }

  async ready() {
    try { return (await fetch(`${this.target}/actuator/health/readiness`)).ok; } catch { return false; }
  }

  async alive() { return await docker('inspect', '-f', '{{.State.Running}}', this.container) === 'true'; }

  stop() { return docker('rm', '-f', this.container); }

  async memory() { return parseMemory(await inContainer(this.container, 'cat /proc/1/smaps_rollup')); }

  async cpuSeconds() {
    return Number(/usage_usec (\d+)/.exec(await inContainer(this.container, 'cat /sys/fs/cgroup/cpu.stat'))[1]) / 1e6;
  }

  /** k6 aşamasını yürütür; sürerken bellek örnekleri toplar. */
  async load(phase) {
    const out = join(this.output, `${phase}.json`);
    let running = true;
    const samples = [];
    const sampler = (async () => {
      while (running) {
        samples.push(await this.memory().catch(() => null));
        await sleep(SAMPLE_INTERVAL_MS);
      }
    })();
    try {
      const { stderr } = await run('k6', ['run', '--quiet', ...Object.entries({ SERVICE: this.service, TARGET: this.target, PEERS: this.peers, PHASE: phase, OUT: out })
        .flatMap(([name, value]) => ['-e', `${name}=${value}`]), join(HERE, 'load.js')], { maxBuffer: MAX_OUTPUT });
      if (stderr.trim()) console.error(stderr.trim().slice(0, 2000));
    } finally {
      running = false;
      await sampler;
    }
    const usable = samples.filter(Boolean);
    return { ...JSON.parse(readFileSync(out, 'utf8')), peakPss: Math.max(...usable.map(({ pss }) => pss)), lastPss: usable.at(-1).pss };
  }
}

async function authorized(environment, token) {
  const headers = !token ? {} : environment.hasDatabase ? { authorization: `Bearer ${token}` } : { cookie: `ltz_access=${token}` };
  return (await fetch(environment.target + PROTECTED_PATHS[environment.service], { headers })).status;
}

/** Ölçüme başlamadan önce ağın, veritabanının, göçlerin, sahte komşuların ve güvenliğin gerçekten çalıştığını kanıtlar. */
async function checkGates(environment) {
  console.log('Ön koşullar');
  if (environment.hasDatabase) {
    expect(await environment.sql('SELECT 1') === '1', 'PostgreSQL ağ üzerinden doğru parolayla açılıyor');
    expect(await environment.sql('SELECT 1', 'yanlis').then(() => false, () => true), 'PostgreSQL yanlış parolayı reddediyor');
  }
  await environment.start({ jvm: [], docker: [] });
  if (environment.hasDatabase) {
    const files = readdirSync(join(ROOT, 'backend/services', environment.service, 'src/main/resources/db/migration'))
      .filter((name) => /^V\d+__.*\.sql$/.test(name)).length;
    expect(Number(await environment.sql('SELECT count(*) FROM flyway_schema_history WHERE success')) === files, `Flyway ${files} göçü tamamladı`);
  }
  expect(await environment.ready(), 'readiness UP');
  await inContainer(environment.container, 'bash -c "exec 3<>/dev/tcp/peers/9000"');
  expect(true, 'sahte komşular servis konteynerinin içinden erişilebilir');
  const { token } = await (await fetch(`${environment.peers}/bench/token?user=1`)).json();
  expect(await authorized(environment, token) === 200, 'geçerli token 200');
  expect(await authorized(environment) === 401, 'tokensız istek 401');
  if (environment.hasDatabase) {
    // Gateway imza doğrulamaz, yalnız iletir; bu kontrol token'ı doğrulayan servisler içindir.
    expect(await authorized(environment, `${token.slice(0, -8)}AAAAAAAA`) === 401, 'imzası bozuk token 401');
    await seed(environment);
  }
  await environment.stop();
}

async function seed(environment) {
  const file = join(HERE, `seed-${environment.service}.sql`);
  if (!readdirSync(HERE).includes(`seed-${environment.service}.sql`)) return;
  await environment.sql(`CREATE FUNCTION bench_id(prefix text, number bigint) RETURNS uuid LANGUAGE sql IMMUTABLE AS
    $$ SELECT (prefix || '-0000-4000-8000-' || lpad(to_hex(number), 12, '0'))::uuid $$;
    ${readFileSync(file, 'utf8')}
    DROP FUNCTION bench_id`);
  await environment.sql('ANALYZE');
}

async function measure(environment, variant) {
  const readyMs = await environment.start(variant);
  try {
    await sleep(IDLE_MS);
    const idle = await environment.memory();
    await environment.load('warm');
    const cpuBefore = await environment.cpuSeconds();
    const steady = await environment.load('steady');
    const steadyCpu = await environment.cpuSeconds() - cpuBefore;
    const max = await environment.load('max');
    await sleep(IDLE_MS);
    const after = await environment.memory();
    const gc = parseGc(await inContainer(environment.container, 'cat /tmp/gc.log'));
    const [restarts, oom] = (await docker('inspect', '-f', '{{.RestartCount}} {{.State.OOMKilled}}', environment.container)).split(' ');
    const peakRss = Number(/VmHWM:\s+(\d+)/.exec(await inContainer(environment.container, 'cat /proc/1/status'))[1]) / 1024;
    return { readyMs, idlePss: idle.pss, idleRss: idle.rss, loadPss: steady.peakPss, maxPss: max.peakPss, afterPss: after.pss, peakRss,
      cpuSeconds: steadyCpu, p50: steady.p50, p95: steady.p95, p99: steady.p99, throughput: max.perSecond, maxP95: max.p95,
      failureRate: Math.max(steady.failureRate, max.failureRate), dropped: steady.dropped,
      gcCount: gc.count, gcFull: gc.full, gcTotalMs: gc.totalMs, gcMaxMs: gc.maxMs, crashes: Number(restarts) + (oom === 'true' ? 1 : 0) };
  } finally {
    await environment.stop();
  }
}

function table(summaries) {
  const base = summaries.baseline;
  const number = (stat, digits = 0) => `${stat.median.toFixed(digits)} (${stat.min.toFixed(digits)}-${stat.max.toFixed(digits)})`;
  const rows = Object.entries(summaries).map(([name, item]) => {
    const { verdict, saving, rejections } = judge(base, item);
    return [name, number(item.idlePss), number(item.loadPss), number(item.maxPss), number(item.peakRss), `%${saving.toFixed(0)}`,
      number(item.readyMs), number(item.p50, 1), number(item.p95, 1), number(item.throughput), number(item.cpuSeconds, 1),
      `${item.gcCount.median}/${item.gcTotalMs.median.toFixed(0)}ms/${item.gcMaxMs.median.toFixed(0)}ms`, item.failureRate.max.toFixed(4),
      name === 'baseline' ? '-' : [verdict, ...rejections].join(': ')];
  });
  const header = ['Varyant', 'Boş PSS', 'Yük PSS', 'Azami PSS', 'Tepe RSS', 'Kazanç', 'Hazır ms', 'p50', 'p95', 'istek/sn', 'CPU sn', 'GC adet/toplam/en uzun', 'Hata', 'Karar'];
  return [header, header.map(() => '---'), ...rows].map((row) => `| ${row.join(' | ')} |`).join('\n');
}

async function main() {
  const { values, positionals: [service] } = parseArgs({ allowPositionals: true, options: {
    image: { type: 'string' }, jar: { type: 'string', default: '/app/app.jar' }, repeats: { type: 'string', default: '3' },
    variant: { type: 'string', multiple: true, default: [] }, out: { type: 'string' } } });
  if (!PROTECTED_PATHS[service] || !values.image) {
    throw new Error(`Kullanım: bench.mjs <${Object.keys(PROTECTED_PATHS).join('|')}> --image <imaj> [--repeats 3] --variant "ad=-XX:..."`);
  }
  const variants = [parseVariant('baseline='), ...values.variant.map(parseVariant)];
  const environment = new Environment(service, values.image, values.jar);
  process.once('SIGINT', () => { environment.down(); process.exit(130); });
  const runs = Object.fromEntries(variants.map(({ name }) => [name, []]));
  const record = async (variant, label) => {
    const result = await measure(environment, variant);
    // Ayarsız servis bile hata veriyorsa yük ya da sahte komşu yanlıştır; karşılaştırma anlamsız olur.
    if (variant.name === 'baseline' && result.failureRate > 0) throw new Error(`Temel ölçümde hata oranı ${result.failureRate}; seri geçersiz.`);
    runs[variant.name].push(result);
    console.log(`${label} ${variant.name}: ${JSON.stringify(result, (_, value) => typeof value === 'number' ? Number(value.toFixed(3)) : value)}`);
    if (values.out) writeFileSync(values.out, JSON.stringify({ service, image: values.image, variants, runs }, null, 2));
    return result;
  };
  try {
    await environment.up();
    await checkGates(environment);
    // İlk açılış soğuk disk önbelleğiyle yavaştır; sonucu sayılmaz.
    await measure(environment, variants[0]);
    // Varyantlar turlara dağıtılır; makinedeki yavaş kaymalar tek bir varyanta yüklenmez.
    for (let round = 1; round <= Number(values.repeats); round++) {
      for (const variant of variants) await record(variant, `tur ${round}`);
    }
    const last = await record(variants[0], 'son');
    const drift = Math.max(...['loadPss', 'readyMs', 'p95'].map((key) => Math.abs(changePercent(runs.baseline[0][key], last[key]))));
    console.log(`\nTemel ölçümün baş-son farkı: %${drift.toFixed(1)}${drift > MAX_BASELINE_DRIFT_PERCENT ? ' (SERİ GEÇERSİZ: makine gürültülü)' : ''}\n`);
    console.log(table(Object.fromEntries(Object.entries(runs).map(([name, items]) => [name, summarize(items)]))));
  } finally {
    environment.down();
  }
}

await main().catch((error) => { console.error(error.message); process.exitCode = 1; });
