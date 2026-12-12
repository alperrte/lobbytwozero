#!/usr/bin/env node
// GAME-26 çok servisli, yeniden üretilebilir entegrasyon koşucusu.
//
// Gerçek süreçler: Auth, Game, Library, Review, Community, Content, Event, LFP, Performance ve API Gateway (hepsi kendi jar'ından).
// Tek, etiketli, geçici PostgreSQL ve Mailpit konteyneri; her servis kendi veritabanında. Gerçek kayıt/e-posta doğrulaması/login
// (HttpOnly çerez + CSRF) Gateway üzerinden yapılır. Servis token'ları gerçek Auth'tan alınır.
// Katılımcı adresleri (Game → katılımcı) koşucunun kendi ara vekillerinden geçer: vekiller yalnız aktarım hatalarını
// (yanıtsızlık, kayıp ACK, 503, tutma) taklit eder; katılımcı davranışı gerçek süreçlerdendir.
//
// Sonuçlar üç sınıfa ayrılır ve ayrı raporlanır:
//   [gerçek-login]   gerçek Auth login çerezi/JWT'siyle yapılan çağrılar
//   [servis-token]   gerçek Auth'tan alınan servis token'larıyla yapılan iç uç çağrıları
//   [fixture-token]  yalnız olumsuz yetki senaryoları için koşucunun kendi anahtarıyla imzaladığı (süresi dolmuş/yanlış aud) token'lar
//
// Güvenlik: sır yazdırılmaz (çıktı sıyrılır); dosyaya sır yazılmaz; .env dosyaları okunmaz; yalnız bu koşunun etiketli konteynerleri
// ve süreçleri durdurulur; başarıda da başarısızlıkta da temizlenir. Paylaşılan DEV kaynaklarına dokunmaz.
//
// Kullanım (jar'lar önce derlenmiş olmalı: `mvn -f backend/pom.xml -DskipTests package`):
//   node ops/game26-integration.mjs [--only=<grup,grup>] [--list]
// Gruplar: auth, services, success, reject, failures, crash, concurrency, flag, integrity, upgrade
// 'upgrade': GAME-26 öncesi şema sürümüne (Flyway target) kadar migrate edilmiş örnek veriyle dolu veritabanını güncel migration'larla yükseltir.
import { spawn } from 'node:child_process';
import { randomBytes, randomUUID, generateKeyPairSync, sign } from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import { createServer } from 'node:net';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const backend = path.join(root, 'backend', 'services');
const GROUPS = ['auth', 'services', 'success', 'reject', 'failures', 'crash', 'concurrency', 'flag', 'integrity', 'upgrade'];
const argv = process.argv.slice(2);
if (argv.includes('--list')) { console.log(GROUPS.join('\n')); process.exit(0); }
const onlyArg = argv.find(a => a.startsWith('--only='));
const only = onlyArg ? new Set(onlyArg.slice(7).split(',')) : new Set(GROUPS);
const wants = group => only.has(group);

// ---------------------------------------------------------------------------------------------------- yardımcılar
const label = randomUUID();
const LABEL_KEY = 'ltz.game26-it';
const secrets = [];
const results = [];
const owned = [];
const processes = {};
let category = 'gerçek-login';
const SAFE = ['PATH', 'Path', 'SystemRoot', 'WINDIR', 'ComSpec', 'TEMP', 'TMP', 'JAVA_HOME', 'USERPROFILE', 'HOME', 'DOCKER_HOST', 'DOCKER_CONTEXT', 'DOCKER_CONFIG'];
const safeEnv = (extra = {}) => { const e = {}; for (const n of SAFE) if (process.env[n]) e[n] = process.env[n]; return { ...e, ...extra }; };
const scrub = text => secrets.reduce((t, s) => (s ? t.split(s).join('[REDACTED]') : t),
  String(text).replace(/eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/g, '[JWT]').replace(/(__Host-[A-Za-z_-]+=)[^;\s]+/g, '$1[COOKIE]'));
const log = message => console.log(scrub(message));
const isWindows = process.platform === 'win32';

function run(binary, args, extra = {}, input) {
  return new Promise((resolve, reject) => {
    const child = spawn(binary, args, { env: safeEnv(extra), windowsHide: true });
    let out = '', err = '';
    child.stdout.on('data', d => { out += d; });
    child.stderr.on('data', d => { err += d; });
    child.once('error', reject);
    child.once('close', code => code === 0 ? resolve(out.trim()) : reject(new Error(`${binary} ${args[0]} exit ${code}: ${scrub(err).slice(-400)}`)));
    if (input !== undefined) child.stdin.end(input);
  });
}
async function waitFor(action, name, timeout = 90000, step = 250) {
  const end = Date.now() + timeout;
  do { const v = await action(); if (v) return v; await delay(step); } while (Date.now() < end);
  throw new Error(`Timeout: ${name}`);
}
const tryWait = (action, name, timeout) => waitFor(action, name, timeout).catch(() => null);
async function freePort() {
  const s = createServer();
  await new Promise(r => s.listen(0, '127.0.0.1', r));
  const p = s.address().port;
  await new Promise(r => s.close(r));
  return p;
}
function check(name, condition, detail = '') {
  results.push({ name, ok: !!condition, detail: scrub(detail), category });
  log(`[${condition ? 'PASS' : 'FAIL'}] [${category}] ${name}${condition || !detail ? '' : ' :: ' + String(detail).slice(0, 400)}`);
  return !!condition;
}
const asClass = async (name, body) => { const previous = category; category = name; try { return await body(); } finally { category = previous; } };
const section = title => log(`\n== ${title}`);

class CookieJar {
  cookies = new Map();
  accept(headers) {
    for (const line of headers.getSetCookie()) {
      const [pair, ...attributes] = line.split(';');
      const split = pair.indexOf('=');
      const name = pair.slice(0, split), value = pair.slice(split + 1);
      const cookiePath = attributes.find(a => /^\s*path=/i.test(a))?.trim().slice(5) || '/';
      if (attributes.some(a => /^\s*max-age=0\s*$/i.test(a))) this.cookies.delete(name);
      else this.cookies.set(name, { value, path: cookiePath });
    }
  }
  get(name) { return this.cookies.get(name)?.value; }
  header(requestPath) {
    return [...this.cookies].filter(([, c]) => requestPath === c.path || requestPath.startsWith(c.path.endsWith('/') ? c.path : c.path + '/'))
      .map(([name, c]) => `${name}=${c.value}`).join('; ');
  }
}

async function http_(origin, route, { method = 'GET', body, token, headers = {}, timeout = 25000 } = {}) {
  const h = { ...headers };
  if (body !== undefined) h['Content-Type'] = 'application/json';
  if (token) h.Authorization = `Bearer ${token}`;
  try {
    const r = await fetch(origin + route, { method, headers: h, body: body === undefined ? undefined : JSON.stringify(body), redirect: 'manual', signal: AbortSignal.timeout(timeout) });
    const text = await r.text();
    let json; try { json = text ? JSON.parse(text) : undefined; } catch { json = undefined; }
    return { status: r.status, json, text: text.slice(0, 400), headers: r.headers };
  } catch (error) { return { status: 0, text: String(error.message), error }; }
}

// ---------------------------------------------------------------------------------------------------- topoloji
const SERVICES = ['auth', 'game', 'library', 'review', 'community', 'content', 'event', 'lfp', 'performance'];
// Sayan katılımcılar: oyuna bağlı kaydı sayar, yazmayı engeller, kararı Game'den okur (vekil, istemci gizli anahtarı, çözücü var).
const PARTICIPANTS = ['library', 'review', 'community', 'content', 'event', 'lfp'];
// Pasif katılımcı: Performance protokole katılır ama oyuna bağlı kayıtlarını saymaz; hazırlama her zaman PREPARED'dır (karar 2026-12-12).
const PASSIVE = ['performance'];
const ALL_PARTICIPANTS = [...PARTICIPANTS, ...PASSIVE];
const SORTED_PARTICIPANTS = ALL_PARTICIPANTS.map(p => `${p}-service`).sort();
const ports = {}, origins = {}, proxyPorts = {}, proxies = {};
let dbId, dbEnv, baseEnv, authEnv, keys, kid, secretsByClient = {}, mail, gatewayOrigin;
const DEAD = 'http://127.0.0.1:1';

const referenceSql = {
  library: g => `SELECT count(*) FROM library_entries WHERE game_id = '${g}'`,
  review: g => `SELECT (SELECT count(*) FROM game_ratings WHERE game_id = '${g}') + (SELECT count(*) FROM reviews WHERE game_id = '${g}') + (SELECT count(*) FROM game_recommendations WHERE game_id = '${g}')`,
  community: g => `SELECT (SELECT count(*) FROM posts WHERE game_id = '${g}') + (SELECT count(*) FROM forums WHERE game_id = '${g}')`,
  content: g => `SELECT count(*) FROM contents WHERE game_id = '${g}'`,
  event: g => `SELECT count(*) FROM events WHERE game_id = '${g}'`,
  lfp: g => `SELECT count(*) FROM lfp_listings WHERE game_id = '${g}'`,
};

async function startContainers() {
  const password = randomBytes(24).toString('base64url');
  secrets.push(password);
  const id = await run('docker', ['run', '-d', '--label', `${LABEL_KEY}=${label}`, '-p', '127.0.0.1::5432', '-e', 'POSTGRES_PASSWORD',
    '-e', 'POSTGRES_USER=fixture', '-e', 'POSTGRES_DB=postgres', 'postgres:17-alpine'], { POSTGRES_PASSWORD: password });
  owned.push(id); dbId = id;
  const address = await run('docker', ['port', id, '5432/tcp']);
  await waitFor(async () => { try { return (await run('docker', ['exec', id, 'psql', '-U', 'fixture', '-d', 'postgres', '-tAc', 'SELECT 1'])) === '1'; } catch { return false; } }, 'postgres');
  await delay(4000);
  for (const s of SERVICES) {
    await waitFor(async () => { try { await run('docker', ['exec', id, 'psql', '-U', 'fixture', '-d', 'postgres', '-c', `CREATE DATABASE ${s}_it`]); return true; } catch { return false; } }, `create db ${s}`, 30000);
  }
  const mailId = await run('docker', ['run', '-d', '--label', `${LABEL_KEY}=${label}`, '-p', '127.0.0.1::1025', '-p', '127.0.0.1::8025', 'axllent/mailpit:v1.31.0']);
  owned.push(mailId);
  mail = { id: mailId, smtp: (await run('docker', ['port', mailId, '1025/tcp'])).split(':')[1], web: (await run('docker', ['port', mailId, '8025/tcp'])).split(':')[1] };
  dbEnv = { POSTGRES_HOST: '127.0.0.1', POSTGRES_PORT: address.split(':')[1], POSTGRES_USER: 'fixture', POSTGRES_PASSWORD: password,
    DB_AUTH_NAME: 'auth_it', DB_GAME_NAME: 'game_it', DB_LIBRARY_NAME: 'library_it', DB_REVIEW_NAME: 'review_it',
    DB_COMMUNITY_NAME: 'community_it', DB_CONTENT_NAME: 'content_it', DB_EVENT_NAME: 'event_it', DB_LFP_NAME: 'lfp_it', DB_PERFORMANCE_NAME: 'performance_it' };
}
const sql = (db, statement) => run('docker', ['exec', dbId, 'psql', '-U', 'fixture', '-d', `${db}_it`, '-v', 'ON_ERROR_STOP=1', '-tA', '-c', statement]);
const sqlInt = async (db, statement) => Number(await sql(db, statement));

// ---------------------------------------------------------------------------------------------------- süreçler
function jarOf(service) {
  const dir = service === 'gateway' ? 'api-gateway' : `${service}-service`;
  const jar = path.join(backend, dir, 'target', `${dir}-0.0.1-SNAPSHOT.jar`);
  if (!fs.existsSync(jar)) throw new Error(`${dir} jar yok; önce 'mvn -f backend/pom.xml -DskipTests package' çalıştırın.`);
  return jar;
}
function spawnJava(service, env, args, port) {
  const java = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', isWindows ? 'java.exe' : 'java') : 'java';
  const child = spawn(java, ['-Xmx320m', '-jar', jarOf(service), '--server.address=127.0.0.1', `--server.port=${port}`,
    '--management.health.mail.enabled=false', ...args], { env: safeEnv({ LOG_LEVEL: 'WARN', ...env }), windowsHide: true });
  const running = { child, output: '', failed: false, exited: false };
  child.once('error', () => { running.failed = true; });
  child.once('exit', () => { running.exited = true; });
  for (const stream of [child.stdout, child.stderr]) stream.on('data', d => { running.output = (running.output + scrub(d.toString())).slice(-9000); });
  return running;
}
async function launch(service, { env = {}, args = [], key = service } = {}) {
  const running = spawnJava(service, { ...baseEnv, ...env }, args, ports[service]);
  processes[key] = running;
  await waitFor(async () => {
    if (running.failed || running.child.exitCode !== null) throw new Error(`${service} startup failed: ${running.output.slice(-2500)}`);
    try { return (await fetch(origins[service] + '/actuator/health', { signal: AbortSignal.timeout(2000) })).status === 200; } catch { return false; }
  }, `${service} readiness`, 180000);
  return running;
}
async function kill(key) {
  const r = processes[key];
  if (!r) return;
  const { child } = r;
  if (child.pid && child.exitCode === null) {
    const closed = new Promise(res => child.once('exit', res));
    if (isWindows) await run('taskkill', ['/PID', String(child.pid), '/T', '/F']).catch(() => {}); else child.kill('SIGKILL');
    await Promise.race([closed, delay(10000)]);
  }
  delete processes[key];
}

// Game'in başlatma bağımsız değişkenleri; participants varsayılanı application.properties'tedir (yedi katılımcı: altı sayan + Performance).
const gameArgs = ({ enabled = true, worker = true, extra = [] } = {}) => [`--ltz.game.identity.coordination.enabled=${enabled}`,
  `--ltz.game.identity.coordination.worker=${worker}`, '--ltz.game.identity.coordination.stale-after=PT15S',
  '--ltz.game.identity.coordination.poll-interval=PT2S', '--ltz.game.identity.coordination.max-backoff=PT4S',
  '--ltz.game.rating.sync.enabled=false', ...extra];
const resolverArgs = name => [`--ltz.${name}.game-identity.resolver.initial-delay=PT2S`, `--ltz.${name}.game-identity.resolver.poll-interval=PT2S`,
  `--ltz.${name}.game-identity.resolver.grace=PT5S`];
const argsFor = service => PARTICIPANTS.includes(service) ? resolverArgs(service) : [];
const startGame = (options = {}) => launch('game', { env: gameEnv(), args: gameArgs(options) });
const gameEnv = () => ({ ...Object.fromEntries(PARTICIPANTS.map(p => [`${p.toUpperCase()}_SERVICE_URL`, `http://127.0.0.1:${proxyPorts[p]}`])),
  PERFORMANCE_SERVICE_URL: origins.performance });
async function restart(service, options) {
  await kill(service);
  if (service === 'game') return startGame(options);
  return launch(service, { args: argsFor(service) });
}

// ---------------------------------------------------------------------------------------------------- aktarım ara vekilleri
// Game → katılımcı çağrıları vekilden geçer. Kurallar yalnız aktarımı bozar; her şey varsayılan olarak aynen iletilir.
function makeProxy(name, targetPort, port) {
  const state = { rules: [], seen: [], held: [] };
  const forward = (method, url, headers, body) => new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port: targetPort, method, path: url, headers: { ...headers, host: `127.0.0.1:${targetPort}` } }, res => {
      const chunks = [];
      res.on('data', c => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks) }));
    });
    req.once('error', reject);
    req.end(body);
  });
  const reply = (res, upstream) => { res.writeHead(upstream.status, upstream.headers); res.end(upstream.body); };
  const server = http.createServer((req, res) => {
    const chunks = [];
    req.on('data', c => chunks.push(c));
    req.on('end', async () => {
      const body = Buffer.concat(chunks);
      const key = `${req.method} ${req.url}`;
      state.seen.push(key);
      const rule = state.rules.find(r => r.when.test(key));
      if (rule && rule.times !== undefined && --rule.times < 0) state.rules.splice(state.rules.indexOf(rule), 1);
      const action = rule ? rule.action : 'pass';
      if (rule && rule.times === 0) state.rules.splice(state.rules.indexOf(rule), 1);
      try {
        if (action === 'blackhole') return; // bağlantı açık, yanıt yok (okuma zaman aşımı)
        if (action === 'fail503') { res.writeHead(503, { 'Content-Type': 'application/problem+json' }); return res.end('{"status":503}'); }
        if (action === 'lostAck') { await forward(req.method, req.url, req.headers, body); return req.socket.destroy(); }
        if (action === 'holdRequest') { return state.held.push(() => forward(req.method, req.url, req.headers, body).then(u => reply(res, u)).catch(() => res.destroy())); }
        const upstream = await forward(req.method, req.url, req.headers, body);
        if (action === 'delayResponse') return state.held.push(() => reply(res, upstream));
        reply(res, upstream);
      } catch { res.destroy(); }
    });
  });
  return new Promise(resolve => server.listen(port, '127.0.0.1', () => resolve({
    name, port, server, state,
    rule: (when, action, times) => state.rules.push({ when, action, times }),
    clear: () => { state.rules.length = 0; },
    count: pattern => state.seen.filter(s => pattern.test(s)).length,
    resetSeen: () => { state.seen.length = 0; },
    held: () => state.held.length,
    release: () => { const h = state.held.splice(0); h.forEach(fn => { try { fn(); } catch { /* bağlantı kapanmış */ } }); },
    close: () => new Promise(r => { server.closeAllConnections?.(); server.close(r); }),
  })));
}
const clearProxies = () => { for (const p of PARTICIPANTS) { proxies[p].clear(); proxies[p].resetSeen(); } };
const releaseProxies = () => { for (const p of PARTICIPANTS) proxies[p].release(); };

// ---------------------------------------------------------------------------------------------------- kimlik
async function serviceToken(clientId, audience, secretOverride) {
  const r = await http_(origins.auth, '/internal/v1/service-tokens', { method: 'POST',
    body: { clientId, clientSecret: secretOverride ?? secretsByClient[clientId], audience } });
  if (r.status !== 200) return { status: r.status, text: r.text };
  secrets.push(r.json.accessToken);
  return { status: 200, token: r.json.accessToken, scope: r.json.scope };
}
function fixtureJwt({ subject, audience = ['ltz-api'], type = 'at+jwt', roles, scope, expiresIn = 60, privateKey = keys.privateKey, keyId = kid, issuer = 'ltz-auth' }) {
  const now = Math.floor(Date.now() / 1000);
  const enc = v => Buffer.from(JSON.stringify(v)).toString('base64url');
  const claims = { iss: issuer, aud: audience, sub: subject, iat: now - (expiresIn < 0 ? 600 : 0), nbf: now - (expiresIn < 0 ? 600 : 0), exp: now + expiresIn, jti: randomUUID() };
  if (roles) claims.roles = roles;
  if (scope) claims.scope = scope;
  const unsigned = enc({ alg: 'RS256', typ: type, kid: keyId }) + '.' + enc(claims);
  return unsigned + '.' + sign('RSA-SHA256', Buffer.from(unsigned), privateKey).toString('base64url');
}

const accounts = {};
async function gatewayRequest(account, method, route, body, extraHeaders = {}) {
  await freshLogin(account);
  const headers = { Origin: gatewayOrigin, ...extraHeaders };
  const cookie = account.jar.header(route);
  if (cookie) headers.Cookie = cookie;
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = account.jar.get('__Host-XSRF-TOKEN');
  const r = await http_(gatewayOrigin, route, { method, body, headers });
  if (r.headers) account.jar.accept(r.headers);
  return r;
}
async function loginRequest(account, route, body, expected) {
  const headers = { Origin: gatewayOrigin };
  if (account.jar.header(route)) headers.Cookie = account.jar.header(route);
  const csrf = account.jar.get('__Host-XSRF-TOKEN');
  if (csrf) headers['X-XSRF-TOKEN'] = csrf;
  const r = await http_(gatewayOrigin, route, { method: body === undefined ? 'GET' : 'POST', body, headers });
  if (r.headers) account.jar.accept(r.headers);
  if (expected !== undefined && r.status !== expected) throw new Error(`${route}: beklenen ${expected}, gelen ${r.status} ${r.text}`);
  return r;
}
async function login(account) {
  await loginRequest(account, '/api/v1/auth/csrf', undefined, 204);
  const r = await loginRequest(account, '/api/v1/auth/login', { identifier: account.email, password: account.password }, 200);
  if (r.json?.status !== 'AUTHENTICATED') throw new Error(`login başarısız: ${r.text}`);
  const token = account.jar.get('__Host-ltz_access');
  secrets.push(token);
  account.token = token; account.loggedAt = Date.now();
  await loginRequest(account, '/api/v1/auth/csrf', undefined, 204);
}
async function freshLogin(account) { if (!account.token || Date.now() - account.loggedAt > 20000) await login(account); }
async function bearer(account) { await freshLogin(account); return account.token; }
const direct = async (service, account, method, route, body) => http_(origins[service], route, { method, body, token: await bearer(account) });

async function register(name, roles = []) {
  const suffix = randomUUID().replaceAll('-', '').slice(0, 10);
  const account = { name, jar: new CookieJar(), email: `g26_${suffix}@example.test`, password: randomBytes(24).toString('base64url') };
  secrets.push(account.password, account.email);
  await loginRequest(account, '/api/v1/auth/csrf', undefined, 204);
  // Auth rastgele parolayı nadiren "tahmin edilebilir" bulur (WEAK_PASSWORD); yeni parolayla yeniden denenir.
  for (let attempt = 0; ; attempt++) {
    const response = await loginRequest(account, '/api/v1/auth/register', { email: account.email, username: `g26_${suffix}`, password: account.password });
    if (response.status === 202) break;
    if (response.status !== 400 || !/WEAK_PASSWORD/.test(response.text) || attempt >= 8) throw new Error(`register: ${response.status} ${response.text}`);
    account.password = randomBytes(24).toString('base64url');
    secrets.push(account.password);
  }
  const code = await waitFor(async () => {
    const found = await (await fetch(`http://127.0.0.1:${mail.web}/api/v1/search?query=${encodeURIComponent('to:' + account.email)}`)).json();
    for (const summary of found.messages || []) {
      const detail = await (await fetch(`http://127.0.0.1:${mail.web}/api/v1/message/${summary.ID}`)).json();
      const match = String(detail.Text).match(/\b(\d{6})\b/);
      if (match) return match[1];
    }
    return null;
  }, `Mailpit doğrulama kodu (${name})`, 30000);
  secrets.push(code);
  await loginRequest(account, '/api/v1/auth/email-verification/confirm', { email: account.email, code, password: account.password }, 204);
  await login(account);
  account.id = (await loginRequest(account, '/api/v1/auth/me', undefined, 200)).json.accountId;
  for (const role of roles) {
    await sql('auth', `INSERT INTO account_roles(account_id, role_id, granted_by) SELECT '${account.id}', r.id, '${account.id}' FROM roles r WHERE r.code = '${role}'`);
  }
  if (roles.length) { account.token = null; await login(account); }
  accounts[name] = account;
  return account;
}

// ---------------------------------------------------------------------------------------------------- alan yardımcıları
let appIdCounter = 100000;
const nextAppId = () => String(++appIdCounter);
const admin = () => accounts.admin;
const adminGw = (method, route, body, headers) => gatewayRequest(admin(), method, route, body, headers);
async function newGame(title, { steam = false } = {}) {
  const r = await adminGw('POST', '/api/v1/game/admin/games', { title, gameType: 'MAIN_GAME' });
  if (r.status !== 201 && r.status !== 200) throw new Error(`oyun oluşturulamadı: ${r.status} ${r.text}`);
  const gameId = r.json.gameId ?? r.json.id;
  let appId;
  if (steam) {
    appId = nextAppId();
    await sql('game', `INSERT INTO game_external_refs(id, game_id, provider, external_id, version) VALUES (gen_random_uuid(), '${gameId}', 'STEAM', '${appId}', 0)`);
  }
  return { gameId, appId };
}
const mappedGame = async appId => sql('game', `SELECT game_id FROM game_external_refs WHERE provider='STEAM' AND external_id='${appId}'`);
const keyOf = () => `it-${randomUUID()}`;
const reassign = (appId, from, to, key = keyOf(), account = admin()) => gatewayRequest(account, 'POST', '/api/v1/game/admin/identity/reassign',
  { provider: 'STEAM', externalId: appId, expectedGameId: from, targetGameId: to, evidence: 'Entegrasyon testi gerekçesi' }, { 'Idempotency-Key': key });
const split = (appId, from, key = keyOf()) => gatewayRequest(admin(), 'POST', '/api/v1/game/admin/identity/split',
  { provider: 'STEAM', externalId: appId, expectedGameId: from, evidence: 'Entegrasyon testi ayırma gerekçesi' }, { 'Idempotency-Key': key });
const opStatus = opId => adminGw('GET', `/api/v1/game/admin/identity/operations/${opId}`);
const allAcked = status => status.json?.participants?.length === 7 && status.json.participants.every(p => p.finalizeState === 'ACKED');
const waitAcked = async (opId, timeout = 60000) => tryWait(async () => { const s = await opStatus(opId); return allAcked(s) ? s.json : null; }, `ACK ${opId}`, timeout);
const localState = (participant, opId) => sql(participant, `SELECT state FROM game_identity_operations WHERE operation_id='${opId}'`).catch(() => 'ERR');
const waitLocal = async (participant, opId, wanted, timeout = 60000) => (await tryWait(async () => (await localState(participant, opId)) === wanted, `${participant} ${wanted}`, timeout)) === true;
const preparedBlocks = (participant, game) => sqlInt(participant, `SELECT count(*) FROM game_identity_operations WHERE state='PREPARED' AND (source_game_id='${game}' OR target_game_id='${game}')`);
const totalPrepared = async () => { let total = 0; for (const p of PARTICIPANTS) total += await sqlInt(p, `SELECT count(*) FROM game_identity_operations WHERE state='PREPARED'`); return total; };
const audits = () => sqlInt('game', 'SELECT count(*) FROM game_identity_audits');

const apiOf = {
  library: { call: (acc, game) => direct('library', acc, 'POST', '/api/v1/library/entries', { gameId: game }), ok: s => s === 200 || s === 201 },
  review: { call: (acc, game) => direct('review', acc, 'PUT', `/api/v1/review/games/${game}/rating`, { rating: 8 }), ok: s => s === 200 || s === 201 },
  community: { call: (acc, game) => direct('community', acc, 'POST', '/api/v1/community/posts', { body: 'Entegrasyon testi gönderisi', gameId: game }), ok: s => s === 201 || s === 200 },
  content: { call: async (acc, game) => {
    const created = await direct('content', acc, 'POST', '/api/v1/content/contents', { type: 'USER_CONTENT', title: 'Entegrasyon içeriği', summary: 'Özet', body: 'Gövde ' + randomUUID() });
    if (created.status !== 201 && created.status !== 200) return created;
    return direct('content', acc, 'PUT', `/api/v1/content/contents/${created.json.id ?? created.json.contentId}/game`, { gameId: game });
  }, ok: s => s === 200 || s === 201 },
  event: { call: (acc, game) => direct('event', acc, 'POST', '/api/v1/event/events', { type: 'TOURNAMENT', title: 'Entegrasyon Turnuvası', description: 'Eleme usulü oynanır.', gameId: game,
    startsAt: new Date(Date.now() + 86400000).toISOString(), endsAt: new Date(Date.now() + 86400000 + 10800000).toISOString() }), ok: s => s === 201 || s === 200 },
  lfp: { call: (acc, game) => direct('lfp', acc, 'POST', '/api/v1/lfp/listings', { gameId: game, platform: 'PC', roles: ['Support'], playersNeeded: 2, micRequired: true,
    description: 'Akşam rahat ranked, takım oyununa önem veren oyuncular arıyoruz.' }), ok: s => s === 201 || s === 200 },
};
async function makeReference(participant, game, account = accounts.userA) {
  const r = await apiOf[participant].call(account, game);
  return { ok: apiOf[participant].ok(r.status), response: r };
}
const referenceCount = (participant, game) => sqlInt(participant, referenceSql[participant](game));

// ---------------------------------------------------------------------------------------------------- kurulum
async function setup() {
  section('Kurulum: PostgreSQL + Mailpit, gerçek servisler');
  await startContainers();
  keys = generateKeyPairSync('rsa', { modulusLength: 3072 });
  const encodedKey = keys.privateKey.export({ format: 'der', type: 'pkcs8' }).toString('base64');
  const otp = randomBytes(32).toString('base64'), totp = randomBytes(32).toString('base64');
  secrets.push(encodedKey, otp, totp);
  for (const s of [...SERVICES, 'gateway']) { ports[s] = await freePort(); origins[s] = `http://127.0.0.1:${ports[s]}`; }
  for (const p of PARTICIPANTS) proxyPorts[p] = await freePort();
  gatewayOrigin = origins.gateway;
  for (const c of ['game', ...PARTICIPANTS]) { const v = randomBytes(32).toString('base64url'); secrets.push(v); secretsByClient[`${c}-service`] = v; }
  const clientSecrets = Object.fromEntries(['game', ...PARTICIPANTS].map(c => [`AUTH_${c.toUpperCase()}_SERVICE_CLIENT_SECRET`, secretsByClient[`${c}-service`]]));
  baseEnv = { ...dbEnv, ...clientSecrets, AUTH_SERVICE_URL: origins.auth, USER_SERVICE_URL: DEAD, SOCIAL_SERVICE_URL: DEAD,
    GAME_SERVICE_URL: origins.game, LIBRARY_SERVICE_URL: origins.library, REVIEW_SERVICE_URL: origins.review, COMMUNITY_SERVICE_URL: origins.community,
    CONTENT_SERVICE_URL: origins.content, EVENT_SERVICE_URL: origins.event, LFP_SERVICE_URL: origins.lfp, GAME_CATALOG_SYNC_ENABLED: 'false' };
  for (const p of PARTICIPANTS) proxies[p] = await makeProxy(p, ports[p], proxyPorts[p]);
  // Auth (dev profili): yalnız yalıtılmış ortamda ADMIN için TOTP şartı kaldırılır (AUTH_2FA_REQUIRED_ROLES boş).
  authEnv = { SPRING_PROFILES_ACTIVE: 'dev', AUTH_JWT_PRIVATE_KEY: encodedKey, AUTH_OTP_HMAC_KEY: otp, AUTH_TOTP_ENCRYPTION_KEY: totp,
    AUTH_2FA_REQUIRED_ROLES: '', AUTH_PUBLIC_BASE_URL: gatewayOrigin, FRONTEND_PUBLIC_URL: gatewayOrigin, LTZ_AUTH_MAIL_DEVSMTP_HOST: '127.0.0.1',
    LTZ_AUTH_MAIL_DEVSMTP_PORT: mail.smtp };
  await launch('auth', { env: authEnv });
  log('auth up');
  const dead = Object.fromEntries(['MAIL', 'MESSAGING', 'HARDWARE', 'RECOMMENDATION', 'PERFORMANCE', 'ADMIN', 'NOTIFICATION'].map(n => [`${n}_SERVICE_URL`, DEAD]));
  baseEnv = { ...baseEnv, ...dead };
  await Promise.all([
    ...PARTICIPANTS.map(p => launch(p, { args: argsFor(p) })),
    launch('performance'),
    startGame(),
    launch('gateway', { env: { CORS_ALLOWED_ORIGINS: gatewayOrigin } }),
  ]);
  log('tüm servisler ve gateway ayakta');
  kid = (await http_(origins.auth, '/api/v1/auth/.well-known/jwks.json')).json.keys.find(k => k.kty === 'RSA').kid;
}

// ---------------------------------------------------------------------------------------------------- senaryolar
async function groupAuth() {
  section('A. Gerçek login, yetkilendirme, Gateway sınırı');
  await asClass('gerçek-login', async () => {
    const me = await loginRequest(admin(), '/api/v1/auth/me', undefined, 200);
    check('A1 admin gerçek kayıt+SMTP doğrulama+login; /auth/me ADMIN rolü', me.json.roles?.includes('ADMIN'), JSON.stringify(me.json?.roles));
    const meUser = await loginRequest(accounts.userA, '/api/v1/auth/me', undefined, 200);
    check('A1 kullanıcı gerçek login; PLAYER rolü, ADMIN değil', meUser.json.roles?.includes('PLAYER') && !meUser.json.roles.includes('ADMIN'));
    const { gameId, appId } = await newGame('IT Yetki Oyunu', { steam: true });
    const target = (await newGame('IT Yetki Hedef')).gameId;
    check('A2 normal kullanıcı admin reassign -> 403', (await reassign(appId, gameId, target, keyOf(), accounts.userA)).status === 403);
    const anon = await http_(gatewayOrigin, '/api/v1/game/admin/identity/reassign', { method: 'POST', body: {}, headers: { 'Idempotency-Key': keyOf(), Origin: gatewayOrigin } });
    check('A2 token/çerez yok -> 401 (Gateway)', anon.status === 401, `${anon.status}`);
    check('A2 oyun eşlemesi yetkisiz denemelerden etkilenmedi', (await mappedGame(appId)) === gameId);
    const patch = await adminGw('GET', `/api/v1/game/admin/games/${gameId}`);
    const edited = await adminGw('PATCH', `/api/v1/game/admin/games/${gameId}`, { version: patch.json?.version ?? 0, title: 'IT Yetki Oyunu (düzeltildi)' });
    check('A4 admin manuel metadata düzeltmesi -> 200', edited.status === 200, `${edited.status} ${edited.text}`);
    check('A4 normal kullanıcı metadata düzeltmesi -> 403', (await gatewayRequest(accounts.userA, 'PATCH', `/api/v1/game/admin/games/${gameId}`, { version: 1, title: 'x' })).status === 403);
    const archived = await adminGw('POST', `/api/v1/game/admin/games/${target}/archive`, { reason: 'Entegrasyon testi gerekçesi' });
    const restored = await adminGw('POST', `/api/v1/game/admin/games/${target}/restore`, { reason: 'Entegrasyon testi gerekçesi' });
    check('A4 admin arşivleme ve geri alma -> 2xx', archived.status < 300 && restored.status < 300, `${archived.status} ${restored.status}`);
  });
  await asClass('fixture-token', async () => {
    const { gameId, appId } = await newGame('IT Fixture Yetki', { steam: true });
    const target = (await newGame('IT Fixture Hedef')).gameId;
    const headers = { 'Idempotency-Key': keyOf() };
    const body = { provider: 'STEAM', externalId: appId, expectedGameId: gameId, targetGameId: target, evidence: 'Entegrasyon testi gerekçesi' };
    const post = token => http_(origins.game, '/api/v1/game/admin/identity/reassign', { method: 'POST', body, headers: { ...headers }, token });
    check('A2 geçersiz token -> 401', (await post('not-a-jwt')).status === 401);
    check('A2 süresi dolmuş (imzalı) token -> 401', (await post(fixtureJwt({ subject: randomUUID(), roles: ['ADMIN'], expiresIn: -120 }))).status === 401);
    check('A2 yanlış audience token -> 401', (await post(fixtureJwt({ subject: randomUUID(), roles: ['ADMIN'], audience: ['baska-api'] }))).status === 401);
    const foreign = generateKeyPairSync('rsa', { modulusLength: 3072 });
    check('A2 bilinmeyen anahtarla imzalı token -> 401', (await post(fixtureJwt({ subject: randomUUID(), roles: ['ADMIN'], privateKey: foreign.privateKey }))).status === 401);
    check('A2 yanlış issuer token -> 401', (await post(fixtureJwt({ subject: randomUUID(), roles: ['ADMIN'], issuer: 'baska-issuer' }))).status === 401);
    check('A2 servis tipli token admin ucunda -> 401/403', [401, 403].includes((await post(fixtureJwt({ subject: 'svc:game-service', type: 'svc+jwt', audience: ['game-service'], scope: 'game-identity:read' }))).status));
    check('A2 oyun eşlemesi değişmedi', (await mappedGame(appId)) === gameId);
  });
  await asClass('gerçek-login', async () => {
    const probes = [['GET', `/internal/v1/game-identity/operations/${randomUUID()}/decision`], ['POST', `/internal/v1/game-identity/operations/${randomUUID()}/prepare`],
      ['POST', `/internal/v1/game-identity/operations/${randomUUID()}/finalize`], ['GET', `/internal/v1/game-identity/operations/${randomUUID()}`]];
    for (const [method, route] of probes) {
      const r = await adminGw(method, route, method === 'POST' ? {} : undefined);
      check(`A3 iç uç Gateway'den erişilemez: ${method} ${route.replace(/[0-9a-f-]{36}/, '{id}')}`, [401, 403, 404].includes(r.status), `${r.status}`);
    }
  });
}

async function groupServices() {
  section('B. Auth servis kimlikleri: yedi yön × (Game→katılımcı) ve altı karar okuma yönü, olumsuz eşleşmeler');
  await asClass('servis-token', async () => {
    for (const p of PARTICIPANTS) {
      const out = await serviceToken('game-service', `${p}-service`);
      const scopes = (out.scope || '').split(' ');
      check(`B1 game-service -> ${p}-service: prepare/finalize/read`, out.status === 200 && ['game-identity:prepare', 'game-identity:finalize', 'game-identity:read'].every(s => scopes.includes(s)), `${out.status} ${out.scope}`);
    }
    {
      const out = await serviceToken('game-service', 'performance-service');
      const scopes = (out.scope || '').split(' ');
      check('B1 game-service -> performance-service: prepare/finalize/read', out.status === 200 && ['game-identity:prepare', 'game-identity:finalize', 'game-identity:read'].every(s => scopes.includes(s)), `${out.status} ${out.scope}`);
    }
    for (const p of PARTICIPANTS) {
      const out = await serviceToken(`${p}-service`, 'game-service');
      check(`B2 ${p}-service -> game-service: decision:read`, out.status === 200 && (out.scope || '').split(' ').includes('game-identity:decision:read'), `${out.status} ${out.scope}`);
    }
    for (const [from, to] of [['library-service', 'event-service'], ['event-service', 'library-service'], ['lfp-service', 'event-service'], ['event-service', 'lfp-service'],
      ['performance-service', 'game-service'], ['game-service', 'recommendation-service'], ['community-service', 'content-service']]) {
      const out = await serviceToken(from, to);
      const scopes = (out.scope || '').split(' ');
      check(`B3 ${from} -> ${to}: GAME-26 kapsamı verilmez`, out.status !== 200 || !scopes.some(s => s.startsWith('game-identity:')), `${out.status} ${out.scope}`);
    }
    check('B4 yanlış istemci gizli anahtarı reddedilir', (await serviceToken('event-service', 'game-service', randomBytes(32).toString('base64url'))).status === 401);
    check('B4 bilinmeyen istemci reddedilir', (await serviceToken('performance-service', 'game-service', randomBytes(32).toString('base64url'))).status === 401);
  });
  await asClass('servis-token', async () => {
    const opId = randomUUID();
    const body = { contractVersion: 1, kind: 'REASSIGN', sourceGameId: randomUUID(), targetGameId: randomUUID() };
    for (const p of PARTICIPANTS) {
      const decision = (await serviceToken(`${p}-service`, 'game-service')).token;
      const prep = (await serviceToken('game-service', `${p}-service`)).token;
      const wrongAudience = (await serviceToken('game-service', `${PARTICIPANTS[(PARTICIPANTS.indexOf(p) + 1) % 6]}-service`)).token;
      const noToken = await http_(origins[p], `/internal/v1/game-identity/operations/${opId}/prepare`, { method: 'POST', body });
      check(`B5 ${p}: token yok -> 401`, noToken.status === 401);
      check(`B5 ${p}: yanlış aud'lu (başka katılımcı için) token -> 401`, (await http_(origins[p], `/internal/v1/game-identity/operations/${opId}/prepare`, { method: 'POST', body, token: wrongAudience })).status === 401);
      check(`B5 ${p}: karar-okuma token'ı prepare'de -> 401/403`, [401, 403].includes((await http_(origins[p], `/internal/v1/game-identity/operations/${opId}/prepare`, { method: 'POST', body, token: decision })).status));
      const userTok = await bearer(accounts.userA);
      check(`B5 ${p}: kullanıcı JWT'si prepare'de -> 401/403`, [401, 403].includes((await http_(origins[p], `/internal/v1/game-identity/operations/${opId}/prepare`, { method: 'POST', body, token: userTok })).status));
      const adminTok = await bearer(admin());
      check(`B5 ${p}: ADMIN JWT'si prepare'de -> 401/403`, [401, 403].includes((await http_(origins[p], `/internal/v1/game-identity/operations/${opId}/prepare`, { method: 'POST', body, token: adminTok })).status));
      const status = await http_(origins[p], `/internal/v1/game-identity/operations/${randomUUID()}`, { token: prep });
      check(`B5 ${p}: doğru Game token'ı bilinmeyen operasyonu 404 okur`, status.status === 404, `${status.status}`);
      check(`B6 ${p}: Game karar ucu servis token'ıyla bilinmeyen operasyon -> 404`, (await http_(origins.game, `/internal/v1/game-identity/operations/${randomUUID()}/decision`, { token: decision })).status === 404);
    }
    check('B7 Game karar ucu: kullanıcı JWT -> 401/403', [401, 403].includes((await http_(origins.game, `/internal/v1/game-identity/operations/${randomUUID()}/decision`, { token: await bearer(accounts.userA) })).status));
    check('B7 Game karar ucu: token yok -> 401', (await http_(origins.game, `/internal/v1/game-identity/operations/${randomUUID()}/decision`)).status === 401);
    const prepToken = (await serviceToken('game-service', 'library-service')).token;
    check("B7 Game karar ucu: library'e verilmiş token (yanlış aud) -> 401/403", [401, 403].includes((await http_(origins.game, `/internal/v1/game-identity/operations/${randomUUID()}/decision`, { token: prepToken })).status));
  });
}

async function groupSuccess() {
  section('C. Başarılı koordinasyon: 7/7 katılımcı, replay, split, Gateway durum sorgusu');
  await asClass('gerçek-login', async () => {
    const before = await audits();
    const { gameId: source, appId } = await newGame('IT Başarı Kaynak', { steam: true });
    const target = (await newGame('IT Başarı Hedef')).gameId;
    const key = keyOf();
    const ok = await reassign(appId, source, target, key);
    check('C1 sıfır referanslı reassign (yedi katılımcı) -> 200 COMMITTED', ok.status === 200 && ok.json?.state === 'COMMITTED', `${ok.status} ${ok.text}`);
    const opId = ok.json?.operationId;
    check('C1 eşleme Game DB\'de hedef oyuna taşındı', (await mappedGame(appId)) === target);
    check('C1 tek denetim kaydı', (await audits()) === before + 1);
    const status = await waitAcked(opId);
    check('C2 Gateway durum sorgusu: 7/7 katılımcı ACKED', !!status, '');
    check('C2 katılımcı adları yedi beklenen servis', status && JSON.stringify(status.participants.map(p => p.participant).sort()) === JSON.stringify(SORTED_PARTICIPANTS), JSON.stringify(status?.participants?.map(p => p.participant)));
    for (const p of ALL_PARTICIPANTS) check(`C3 ${p} yerel operasyon COMMITTED`, (await localState(p, opId)) === 'COMMITTED');
    const replay = await reassign(appId, source, target, key);
    check('C4 aynı anahtar+gövde replay -> aynı operasyon, yeni denetim yok', replay.status === 200 && replay.json?.operationId === opId && (await audits()) === before + 1, `${replay.status} ${replay.text}`);
    check('C4 aynı anahtar farklı gövde -> 409', (await reassign(appId, source, (await newGame('IT Başka Hedef')).gameId, key)).status === 409);
    const writable = await Promise.all(PARTICIPANTS.map(async p => [p, (await makeReference(p, source)).ok]));
    check('C5 COMMITTED sonrası altı katılımcıda yazma engeli yok', writable.every(([, w]) => w), JSON.stringify(writable));
    const sp = await split(nextSteam(), source);
    check('C6 split: var olmayan eşleme -> 404/409 (hata biçimli)', [404, 409].includes(sp.status), `${sp.status} ${sp.text}`);
    const { gameId: splitGame, appId: splitApp } = await newGame('IT Split Kaynak', { steam: true });
    const sp2 = await split(splitApp, splitGame);
    check('C6 split (sıfır referans) -> 200 COMMITTED, yeni oyun', sp2.status === 200 && sp2.json?.state === 'COMMITTED' && sp2.json?.gameId && sp2.json.gameId !== splitGame, `${sp2.status} ${sp2.text}`);
    check('C6 split 7/7 ACK', !!(await waitAcked(sp2.json?.operationId)));
    // Performance oyuna bağlı kayıtlarını saymaz: kaynak oyuna bağlı bir Performance oturumu işlemi reddettirmez.
    const { gameId: perfSource, appId: perfApp } = await newGame('IT Performance Kaynak', { steam: true });
    const perfTarget = (await newGame('IT Performance Hedef')).gameId;
    await sql('performance', `INSERT INTO performance_sessions(id,user_id,game_id,game_title,source,status,started_at,ended_at,version,created_at,updated_at) VALUES ('${randomUUID()}','${randomUUID()}','${perfSource}','Oyun','MANUAL','COMPLETED',now() - interval '1 hour',now(),0,now(),now())`);
    const perf = await reassign(perfApp, perfSource, perfTarget);
    check('C8 Performance oturumu bağlı oyun yine taşınır (Performance saymaz) -> 200 COMMITTED', perf.status === 200 && perf.json?.state === 'COMMITTED', `${perf.status} ${perf.text}`);
    check('C8 Performance yerel kaydı COMMITTED, oturum kaydı korundu', !!(await waitLocal('performance', perf.json?.operationId, 'COMMITTED')) && (await sqlInt('performance', `SELECT count(*) FROM performance_sessions WHERE game_id='${perfSource}'`)) === 1);
  });
  await asClass('servis-token', async () => {
    const lastOp = await sql('game', `SELECT operation_id FROM game_identity_operations WHERE state='COMMITTED' ORDER BY created_at DESC LIMIT 1`);
    for (const p of PARTICIPANTS) {
      const t = (await serviceToken(`${p}-service`, 'game-service')).token;
      const d = await http_(origins.game, `/internal/v1/game-identity/operations/${lastOp}/decision`, { token: t });
      check(`C7 ${p} Game'den kalıcı kararı okur (COMMITTED)`, d.status === 200 && d.json?.state === 'COMMITTED' && d.json.participants.length === 7, `${d.status} ${d.text}`);
    }
  });
}
const nextSteam = () => nextAppId();

async function groupReject() {
  section('D. Altı katılımcının her birinde gerçek referans -> 409, eşleme değişmez, kullanıcı verisi korunur');
  await asClass('gerçek-login', async () => {
    for (const side of ['source', 'target']) {
      for (const p of PARTICIPANTS) {
        const { gameId: source, appId } = await newGame(`IT Ret ${p} ${side}`, { steam: true });
        const target = (await newGame(`IT Ret hedef ${p}`)).gameId;
        const refGame = side === 'source' ? source : target;
        const created = await makeReference(p, refGame);
        if (!check(`D0 ${p}: ${side} oyunda gerçek referans oluşturuldu`, created.ok, `${created.response.status} ${created.response.text}`)) continue;
        const countBefore = await referenceCount(p, refGame);
        const auditsBefore = await audits();
        const r = await reassign(appId, source, target);
        check(`D1 ${p}/${side}: referans varken reassign -> 409 GAME_REFERENCES_EXIST`, r.status === 409 && /GAME_REFERENCES_EXIST/.test(r.text), `${r.status} ${r.text}`);
        check(`D2 ${p}/${side}: eşleme değişmedi`, (await mappedGame(appId)) === source);
        check(`D3 ${p}/${side}: kullanıcı verisi korundu (referans sayısı aynı)`, (await referenceCount(p, refGame)) === countBefore && countBefore >= 1);
        check(`D4 ${p}/${side}: denetim kaydı eklenmedi`, (await audits()) === auditsBefore);
        const opId = r.json?.operationId;
        const st = opId ? await opStatus(opId) : null;
        check(`D5 ${p}/${side}: operasyon ABORTED, kalıcı karar`, st?.json?.state === 'ABORTED', JSON.stringify(st?.json).slice(0, 200));
        const delivered = opId ? await waitAcked(opId, 45000) : null;
        check(`D6 ${p}/${side}: ABORTED kararı 6/6 katılımcıya teslim edildi`, !!delivered);
        const blocks = (await Promise.all(PARTICIPANTS.map(q => preparedBlocks(q, source)))).reduce((a, b) => a + b, 0);
        check(`D7 ${p}/${side}: hiçbir katılımcıda engel kalmadı`, blocks === 0, String(blocks));
        const free = await Promise.all(PARTICIPANTS.filter(q => q !== p).slice(0, 2).map(async q => [q, (await makeReference(q, source, accounts.userB)).ok]));
        check(`D8 ${p}/${side}: engel kalktıktan sonra yazma serbest`, free.every(([, w]) => w), JSON.stringify(free));
      }
    }
    section('D9. Birden çok katılımcıda eşzamanlı referans');
    const { gameId: source, appId } = await newGame('IT Çoklu Ret', { steam: true });
    const target = (await newGame('IT Çoklu Ret Hedef')).gameId;
    for (const p of ['library', 'event', 'lfp', 'content']) await makeReference(p, source);
    const r = await reassign(appId, source, target);
    check('D9 üç+ katılımcıda referans -> 409 GAME_REFERENCES_EXIST', r.status === 409 && /GAME_REFERENCES_EXIST/.test(r.text), `${r.status} ${r.text}`);
    check('D9 eşleme değişmedi ve referanslar korundu', (await mappedGame(appId)) === source && (await referenceCount('library', source)) === 1 && (await referenceCount('event', source)) === 1);
    check('D9 ABORTED ve altı katılımcıya teslim', !!(await waitAcked(r.json?.operationId, 45000)));
  });
}

async function groupFailures() {
  section('E. Katılımcı ve altyapı hataları');
  await asClass('gerçek-login', async () => {
    for (const p of PARTICIPANTS) {
      const { gameId: source, appId } = await newGame(`IT Kapalı ${p}`, { steam: true });
      const target = (await newGame(`IT Kapalı hedef ${p}`)).gameId;
      await kill(p);
      const r = await reassign(appId, source, target);
      check(`E1 ${p} kapalıyken reassign -> 503, eşleme değişmedi`, r.status === 503 && (await mappedGame(appId)) === source, `${r.status} ${r.text}`);
      const opId = r.json?.operationId;
      const aborted = opId ? (await opStatus(opId)).json?.state : null;
      check(`E1 ${p} kapalıyken operasyon ABORTED (kalıcı)`, aborted === 'ABORTED', String(aborted));
      await launch(p, { args: argsFor(p) });
      check(`E2 ${p} dönünce ABORTED kararı tüm katılımcılara teslim edildi`, !!(await waitAcked(opId, 90000)));
      check(`E2 ${p} yerel durum: karar uygulandı ya da hiç hazırlanmadı (engel yok)`, (await preparedBlocks(p, source)) === 0);
      const retry = await reassign(appId, source, target);
      check(`E3 ${p} dönünce yeni anahtarla reassign -> 200 COMMITTED`, retry.status === 200 && retry.json?.state === 'COMMITTED', `${retry.status} ${retry.text}`);
    }
    for (const p of ['event', 'lfp', 'library']) {
      const { gameId: source, appId } = await newGame(`IT Zaman aşımı ${p}`, { steam: true });
      const target = (await newGame(`IT Zaman aşımı hedef ${p}`)).gameId;
      proxies[p].rule(/prepare/, 'blackhole');
      const r = await reassign(appId, source, target);
      check(`E4 ${p} prepare yanıtsız (okuma zaman aşımı) -> 503 ve eşleme sabit`, r.status === 503 && (await mappedGame(appId)) === source, `${r.status} ${r.text}`);
      clearProxies();
      check(`E4 ${p} zaman aşımı sonrası ABORTED teslim edildi`, !!(await waitAcked(r.json?.operationId, 60000)));
      check(`E4 ${p} engel kalmadı`, (await preparedBlocks(p, source)) === 0);
    }
    for (const p of ['lfp', 'content']) {
      const { gameId: source, appId } = await newGame(`IT Kayıp ACK ${p}`, { steam: true });
      const target = (await newGame(`IT Kayıp ACK hedef ${p}`)).gameId;
      proxies[p].rule(/finalize/, 'lostAck', 2);
      const r = await reassign(appId, source, target);
      check(`E5 ${p} finalize yanıtı kayıp: karar yine COMMITTED döner`, r.status === 200 && r.json?.state === 'COMMITTED', `${r.status} ${r.text}`);
      check(`E5 ${p} yeniden teslimle sonunda 6/6 ACKED`, !!(await waitAcked(r.json?.operationId, 60000)));
      check(`E5 ${p} yerel durum COMMITTED (idempotent tekrar)`, (await localState(p, r.json.operationId)) === 'COMMITTED' && proxies[p].count(/finalize/) >= 2, String(proxies[p].count(/finalize/)));
      clearProxies();
    }
    {
      const { gameId: source, appId } = await newGame('IT Finalize 503', { steam: true });
      const target = (await newGame('IT Finalize 503 hedef')).gameId;
      proxies.event.rule(/finalize/, 'fail503', 3);
      const r = await reassign(appId, source, target);
      check('E6 event finalize 503 (3 kez): COMMITTED döner ve sonunda ACKED', r.status === 200 && !!(await waitAcked(r.json?.operationId, 90000)), `${r.status}`);
      clearProxies();
    }
    {
      const { gameId: source, appId } = await newGame('IT Auth kapalı', { steam: true });
      const target = (await newGame('IT Auth kapalı hedef')).gameId;
      const adminToken = await bearer(admin());
      // Game servis token'ı önbelleğe alır; önbellek sıcakken Auth kesintisi fark edilmez (beklenen).
      // Gerçek "token alınamaz" durumu için Game yeniden başlatılır (önbellek boş), yönetici JWKS'i ısıtılır, sonra Auth kapatılır.
      await kill('game');
      await startGame();
      await http_(origins.game, `/api/v1/game/admin/identity/operations/${randomUUID()}`, { token: adminToken });
      await kill('auth');
      const r = await http_(origins.game, '/api/v1/game/admin/identity/reassign', { method: 'POST', token: adminToken, headers: { 'Idempotency-Key': keyOf() },
        body: { provider: 'STEAM', externalId: appId, expectedGameId: source, targetGameId: target, evidence: 'Auth kesintisi testi gerekçesi' } });
      check('E7 Auth kapalıyken (servis token alınamaz) reassign -> 503, eşleme sabit', r.status === 503 && (await mappedGame(appId)) === source, `${r.status} ${r.text}`);
      await launch('auth', { env: authEnv });
      const opId = r.json?.operationId;
      check('E7 Auth dönünce ABORTED teslim edildi', !!(await waitAcked(opId, 90000)));
      const again = await reassign(appId, source, target);
      check('E7 Auth döndükten sonra reassign başarılı', again.status === 200, `${again.status} ${again.text}`);
    }
  });
}

async function groupCrash() {
  section('F. Gerçek süreç çöküşü ve kurtarma (yalnız bu koşunun süreçleri sonlandırılır)');
  await asClass('gerçek-login', async () => {
    // F1: Game, karar verilmeden (son katılımcı hazırlanırken) çöker.
    {
      const { gameId: source, appId } = await newGame('IT Çökme 1', { steam: true });
      const target = (await newGame('IT Çökme 1 hedef')).gameId;
      proxies.review.rule(/prepare/, 'delayResponse');
      const pending = reassign(appId, source, target).catch(() => null);
      const held = await tryWait(async () => proxies.review.held() >= 1, 'review prepare tutuldu', 60000);
      check('F1 son katılımcının prepare yanıtı tutuldu (karar yok)', held === true);
      const opId = await sql('game', `SELECT operation_id FROM game_identity_operations WHERE source_game_id='${source}' ORDER BY created_at DESC LIMIT 1`);
      check('F1 Game operasyonu PREPARING', (await sql('game', `SELECT state FROM game_identity_operations WHERE operation_id='${opId}'`)) === 'PREPARING');
      check('F1 katılımcılar PREPARED ve yazmaya karşı engelli', (await preparedBlocks('library', source)) === 1 && (await preparedBlocks('event', source)) === 1 && (await preparedBlocks('lfp', source)) === 1);
      const blocked = await makeReference('library', source, accounts.userB);
      check('F1 engel gerçekten yazmayı reddeder (409)', blocked.response.status === 409, `${blocked.response.status}`);
      await kill('game');
      clearProxies();
      await pending;
      await delay(12000);
      check('F1 Game kapalıyken (karar PENDING/ulaşılamaz) katılımcı çözücüleri engeli KALDIRMAZ', (await preparedBlocks('library', source)) === 1 && (await preparedBlocks('lfp', source)) === 1);
      const blockedDown = await makeReference('library', source, accounts.userB);
      check('F1 Game kapalıyken de yazma başarılı olmaz (409/503)', blockedDown.response.status === 409 || blockedDown.response.status === 503, `${blockedDown.response.status}`);
      await startGame();
      const ended = await tryWait(async () => (await sql('game', `SELECT state FROM game_identity_operations WHERE operation_id='${opId}'`)) === 'ABORTED', 'Game kurtarma ABORTED', 90000);
      check('F1 Game yeniden başlayınca kararsız operasyon iptal edilir (ABORTED)', ended === true);
      check('F1 kurtarma sonrası altı katılımcıya teslim', !!(await waitAcked(opId, 90000)));
      check('F1 eşleme değişmedi, engel kalmadı', (await mappedGame(appId)) === source && (await Promise.all(PARTICIPANTS.map(q => preparedBlocks(q, source)))).every(n => n === 0));
    }
    // F2: Game COMMITTED sonrası, finalize teslim edilmeden çöker; Game işçisi kapalı → katılımcı çözücüleri COMMITTED'ı kendi uygular.
    {
      const { gameId: source, appId } = await newGame('IT Çökme 2', { steam: true });
      const target = (await newGame('IT Çökme 2 hedef')).gameId;
      for (const p of PARTICIPANTS) proxies[p].rule(/finalize/, 'fail503');
      const r = await reassign(appId, source, target);
      check('F2 finalize teslim edilemese de karar COMMITTED ve eşleme taşındı', r.status === 200 && r.json?.state === 'COMMITTED' && (await mappedGame(appId)) === target, `${r.status} ${r.text}`);
      const opId = r.json?.operationId;
      check('F2 katılımcılar hâlâ PREPARED (karar ulaşmadı)', (await totalPrepared()) >= 6);
      await kill('game');
      await startGame({ worker: false });
      check('F2 Game işçisi kapalı: finalize bekleyen teslimler PENDING', (await sqlInt('game', `SELECT count(*) FROM game_identity_operation_participants WHERE operation_id='${opId}' AND finalize_state='PENDING'`)) === 6);
      for (const p of PARTICIPANTS) {
        check(`F2 ${p} çözücüsü Game'den kalıcı COMMITTED kararını alıp kendi engelini kaldırdı`, await waitLocal(p, opId, 'COMMITTED', 90000));
      }
      check('F2 çözücü sonrası hiçbir katılımcıda engel yok', (await Promise.all(PARTICIPANTS.map(q => preparedBlocks(q, source)))).every(n => n === 0));
      clearProxies();
      await kill('game');
      await startGame();
      check('F2 Game işçisi dönünce teslimler idempotent ACKED', !!(await waitAcked(opId, 90000)));
    }
    // F3: Game ABORTED sonrası, finalize teslim edilmeden çöker.
    {
      const { gameId: source, appId } = await newGame('IT Çökme 3', { steam: true });
      const target = (await newGame('IT Çökme 3 hedef')).gameId;
      await makeReference('lfp', target);
      for (const p of PARTICIPANTS) proxies[p].rule(/finalize/, 'fail503');
      const r = await reassign(appId, source, target);
      check('F3 LFP referansı: karar ABORTED (409)', r.status === 409 && /GAME_REFERENCES_EXIST/.test(r.text), `${r.status} ${r.text}`);
      const opId = r.json?.operationId;
      await kill('game');
      await startGame({ worker: false });
      for (const p of PARTICIPANTS.filter(x => x !== 'lfp')) check(`F3 ${p} çözücüsü Game'den ABORTED'ı alıp engeli kaldırdı`, await waitLocal(p, opId, 'ABORTED', 90000) || (await preparedBlocks(p, source)) === 0);
      check('F3 hiçbir katılımcıda engel kalmadı', (await Promise.all(PARTICIPANTS.map(q => preparedBlocks(q, source)))).every(n => n === 0));
      clearProxies();
      await kill('game');
      await startGame();
      check('F3 Game işçisi dönünce teslimler ACKED', !!(await waitAcked(opId, 90000)));
      check('F3 eşleme değişmedi', (await mappedGame(appId)) === source);
    }
    // F4/F5: katılımcı PREPARED iken (finalize öncesi) çöker ve yeniden başlar; durum dayanıklıdır.
    for (const p of ['content', 'event', 'lfp', 'library']) {
      const { gameId: source, appId } = await newGame(`IT Katılımcı çökmesi ${p}`, { steam: true });
      const target = (await newGame(`IT Katılımcı çökmesi hedef ${p}`)).gameId;
      proxies[p].rule(/finalize/, 'fail503');
      const r = await reassign(appId, source, target);
      const opId = r.json?.operationId;
      check(`F4 ${p}: karar COMMITTED, ${p} hâlâ PREPARED`, r.status === 200 && (await localState(p, opId)) === 'PREPARED', `${r.status} ${await localState(p, opId)}`);
      await kill(p);
      await launch(p, { args: argsFor(p) });
      check(`F4 ${p}: yeniden başlayınca PREPARED kayıt dayanıklı ve engel sürüyor`, (await preparedBlocks(p, source)) === 1 || (await localState(p, opId)) === 'COMMITTED');
      check(`F5 ${p}: yeniden başlayan katılımcı kararı (çözücü ya da yeniden teslim) uygular`, await waitLocal(p, opId, 'COMMITTED', 90000));
      clearProxies();
      check(`F5 ${p}: sonunda 6/6 ACKED`, !!(await waitAcked(opId, 90000)));
    }
  });
}

async function groupConcurrency() {
  section('G. Deterministik eşzamanlılık');
  await asClass('gerçek-login', async () => {
    {
      const { gameId: source, appId } = await newGame('IT Yazma-hazırlık', { steam: true });
      const target = (await newGame('IT Yazma-hazırlık hedef')).gameId;
      proxies.review.rule(/prepare/, 'delayResponse');
      const pending = reassign(appId, source, target);
      check('G1 prepare ortasında (review tutuluyor)', (await tryWait(async () => proxies.review.held() >= 1, 'review tutuldu', 60000)) === true);
      const lib = await makeReference('library', source, accounts.userB);
      const ev = await makeReference('event', source, accounts.userB);
      const lf = await makeReference('lfp', source, accounts.userB);
      const co = await makeReference('community', source, accounts.userB);
      check('G1 hazırlanmış katılımcılara eşzamanlı yazma 409 GAME_IDENTITY_OPERATION_IN_PROGRESS (library, event, lfp)', [lib, ev, lf].every(x => x.response.status === 409 && /GAME_IDENTITY_OPERATION_IN_PROGRESS/.test(x.response.text)), `${lib.response.status} ${ev.response.status} ${lf.response.status}`);
      void co; // Community henüz hazırlanmamış olabilir; yazma sonucu hazırlığı etkileyebilir (aşağıdaki sonuç bunu kabul eder).
      proxies.review.release();
      const done = await pending;
      const committedOrRejected = done.status === 200 ? 'COMMITTED' : (done.status === 409 ? 'REJECTED' : 'OTHER');
      check('G1 hazırlık, eşzamanlı yazmadan sonra tutarlı sonuçlanır (200 ya da 409 GAME_REFERENCES_EXIST)', committedOrRejected !== 'OTHER', `${done.status} ${done.text}`);
      clearProxies();
      if (done.json?.operationId) await waitAcked(done.json.operationId, 60000);
    }
    {
      const { gameId: source, appId } = await newGame('IT Aynı kaynak', { steam: true });
      const t1 = (await newGame('IT Aynı kaynak hedef 1')).gameId;
      const t2 = (await newGame('IT Aynı kaynak hedef 2')).gameId;
      const [a, b] = await Promise.all([reassign(appId, source, t1), reassign(appId, source, t2)]);
      const wins = [a, b].filter(r => r.status === 200).length;
      check('G2 aynı kaynağa iki farklı anahtar: tam biri başarılı, diğeri 409', wins === 1 && [a, b].filter(r => r.status === 409).length === 1, `${a.status} ${b.status}`);
      const mapped = await mappedGame(appId);
      check('G2 eşleme kazanan hedefe işaret eder (tek mutasyon)', (a.status === 200 && mapped === t1) || (b.status === 200 && mapped === t2));
      check('G2 tek denetim kaydı kaynağa dair', (await sqlInt('game', `SELECT count(*) FROM game_identity_audits a JOIN game_external_refs r ON r.id = a.reference_id WHERE r.provider='STEAM' AND r.external_id='${appId}'`)) === 1);
      await waitAcked((a.status === 200 ? a : b).json?.operationId, 60000);
    }
    {
      const A = await newGame('IT Çapraz A', { steam: true }), B = await newGame('IT Çapraz B', { steam: true });
      const [x, y] = await Promise.all([reassign(A.appId, A.gameId, B.gameId), reassign(B.appId, B.gameId, A.gameId)]);
      check('G3 çapraz operasyonlar: yanıtlar yalnız 200/409', [x, y].every(r => r.status === 200 || r.status === 409), `${x.status} ${y.status}`);
      check('G3 her eşleme beklenen nihai değerde (başarıya göre)', (await mappedGame(A.appId)) === (x.status === 200 ? B.gameId : A.gameId) && (await mappedGame(B.appId)) === (y.status === 200 ? A.gameId : B.gameId));
      await delay(5000);
      for (const r of [x, y]) if (r.json?.operationId) await waitAcked(r.json.operationId, 60000);
      check('G3 kilitli kalan hazırlık yok', (await totalPrepared()) === 0);
    }
    {
      const { gameId: source, appId } = await newGame('IT Aynı anahtar', { steam: true });
      const target = (await newGame('IT Aynı anahtar hedef')).gameId;
      const key = keyOf();
      const all = await Promise.all([1, 2, 3, 4].map(() => reassign(appId, source, target, key)));
      const opIds = new Set(all.filter(r => r.json?.operationId).map(r => r.json.operationId));
      check('G4 aynı anahtar eşzamanlı ×4: tek operasyon, tek mutasyon', opIds.size === 1 && (await sqlInt('game', `SELECT count(*) FROM game_identity_operations WHERE idempotency_key='${key}'`)) === 1 && (await mappedGame(appId)) === target, `${all.map(r => r.status)}`);
      const diff = await reassign(appId, source, (await newGame('IT başka')).gameId, key);
      check('G5 aynı anahtar farklı gövde -> 409', diff.status === 409, `${diff.status}`);
      await waitAcked([...opIds][0], 60000);
    }
    {
      const games = await Promise.all([1, 2, 3, 4].map(i => newGame(`IT Paralel ${i}`, { steam: true })));
      const targets = await Promise.all([1, 2, 3, 4].map(i => newGame(`IT Paralel hedef ${i}`)));
      const out = await Promise.all(games.map((g, i) => reassign(g.appId, g.gameId, targets[i].gameId)));
      check('G6 ilgisiz paralel operasyonlar: dördü de COMMITTED', out.every(r => r.status === 200 && r.json?.state === 'COMMITTED'), out.map(r => r.status).join(','));
      for (const r of out) await waitAcked(r.json?.operationId, 60000);
    }
    {
      // Birden fazla kurtarma işçisi: ikinci Game örneği aynı veritabanını paylaşır; teslimler tek sefer ve tutarlı uygulanır.
      ports.game2 = await freePort(); origins.game2 = `http://127.0.0.1:${ports.game2}`;
      const second = spawnJava('game', { ...baseEnv, ...gameEnv() }, gameArgs(), ports.game2);
      processes.game2 = second;
      await waitFor(async () => { try { return (await fetch(origins.game2 + '/actuator/health', { signal: AbortSignal.timeout(2000) })).status === 200; } catch { return false; } }, 'game2 hazır', 180000);
      const { gameId: source, appId } = await newGame('IT İki işçi', { steam: true });
      const target = (await newGame('IT İki işçi hedef')).gameId;
      for (const p of PARTICIPANTS) proxies[p].rule(/finalize/, 'fail503', 2);
      const r = await reassign(appId, source, target);
      const opId = r.json?.operationId;
      check('G7 iki Game işçisi: teslimler sonunda 6/6 ACKED', r.status === 200 && !!(await waitAcked(opId, 90000)));
      check('G7 her katılımcıda tek yerel operasyon kaydı, COMMITTED', (await Promise.all(PARTICIPANTS.map(async p => (await sqlInt(p, `SELECT count(*) FROM game_identity_operations WHERE operation_id='${opId}'`)) === 1 && (await localState(p, opId)) === 'COMMITTED'))).every(Boolean));
      clearProxies();
      await kill('game2');
      delete ports.game2;
    }
  });
}

async function groupFlag() {
  section('H. Özellik bayrağı ve yapılandırma');
  await asClass('gerçek-login', async () => {
    const defaults = fs.readFileSync(path.join(backend, 'game-service/src/main/resources/application.properties'), 'utf8');
    check('H1 varsayılan bayrak değeri application.properties içinde false', /^ltz\.game\.identity\.coordination\.enabled=false$/m.test(defaults));
    const { gameId: source, appId } = await newGame('IT Bayrak kapalı', { steam: true });
    const target = (await newGame('IT Bayrak kapalı hedef')).gameId;
    const { gameId: s2, appId: a2 } = await newGame('IT Bayrak split', { steam: true });
    const opBefore = await sql('game', `SELECT operation_id FROM game_identity_operations WHERE state='COMMITTED' ORDER BY created_at DESC LIMIT 1`);
    await kill('game');
    await startGame({ enabled: false });
    const off = await reassign(appId, source, target);
    check('H2 bayrak kapalı: gerçek reassign -> 409 FOREIGN_REFERENCE_SAFETY_UNVERIFIED', off.status === 409 && /FOREIGN_REFERENCE_SAFETY_UNVERIFIED/.test(off.text), `${off.status} ${off.text}`);
    const offSplit = await split(a2, s2);
    check('H2 bayrak kapalı: split -> 409 FOREIGN_REFERENCE_SAFETY_UNVERIFIED', offSplit.status === 409 && /FOREIGN_REFERENCE_SAFETY_UNVERIFIED/.test(offSplit.text), `${offSplit.status} ${offSplit.text}`);
    check('H2 bayrak kapalı: eşlemeler değişmedi', (await mappedGame(appId)) === source && (await mappedGame(a2)) === s2);
    check('H3 bayrak kapalıyken durum sorgusu çalışır', (await opStatus(opBefore)).status === 200);
    const token = (await serviceToken('library-service', 'game-service')).token;
    check('H3 bayrak kapalıyken karar sorgusu çalışır', (await http_(origins.game, `/internal/v1/game-identity/operations/${opBefore}/decision`, { token })).status === 200);
    // Operasyon sürerken bayrak kapatılır: kurtarma/teslim devam eder.
    await kill('game');
    await startGame();
    const mid = await newGame('IT Bayrak ortada', { steam: true });
    const midTarget = (await newGame('IT Bayrak ortada hedef')).gameId;
    for (const p of PARTICIPANTS) proxies[p].rule(/finalize/, 'fail503');
    const r = await reassign(mid.appId, mid.gameId, midTarget);
    const opId = r.json?.operationId;
    check('H4 operasyon COMMITTED, teslim bekliyor', r.status === 200 && (await totalPrepared()) >= 6, `${r.status}`);
    clearProxies();
    await kill('game');
    await startGame({ enabled: false });
    check('H4 bayrak kapatıldıktan sonra da bekleyen teslim tamamlanır (ACKED)', !!(await waitAcked(opId, 90000)));
    check('H4 bayrak kapalıyken katılımcılarda engel kalmadı', (await totalPrepared()) === 0);
    await kill('game');
    await startGame();
    // Eksik katılımcı yapılandırması reddedilir.
    ports.gameBad = await freePort();
    const bad = spawnJava('game', { ...baseEnv, ...gameEnv() }, [...gameArgs(), '--ltz.game.identity.coordination.participants=library-service,review-service,community-service,content-service'], ports.gameBad);
    const exit = await tryWait(async () => bad.child.exitCode !== null, 'Game eksik yapılandırmayla durmalı', 120000);
    check('H5 bayrak açık + eksik katılımcı (event/lfp yok): Game BAŞLAMAZ', exit === true && bad.child.exitCode !== 0 && /Event ve LFP|zorunlu/i.test(bad.output), `exit=${bad.child.exitCode}`);
    if (bad.child.exitCode === null) await run('taskkill', ['/PID', String(bad.child.pid), '/T', '/F']).catch(() => {});
    delete ports.gameBad;
  });
}

async function groupIntegrity() {
  section('I. PostgreSQL bütünlük sorguları (koşu sonu)');
  await asClass('gerçek-login', async () => {
    await delay(3000);
    check('I1 Game: PREPARING durumda kalmış operasyon yok', (await sqlInt('game', `SELECT count(*) FROM game_identity_operations WHERE state='PREPARING'`)) === 0);
    check('I2 Game: bekleyen (PENDING) teslim yok', (await sqlInt('game', `SELECT count(*) FROM game_identity_operation_participants WHERE finalize_state='PENDING'`)) === 0);
    for (const p of ALL_PARTICIPANTS) check(`I3 ${p}: PREPARED kalıntı yok`, (await sqlInt(p, `SELECT count(*) FROM game_identity_operations WHERE state='PREPARED'`)) === 0);
    check('I4 Game: (provider, external_id) tekil eşleme', (await sqlInt('game', `SELECT count(*) FROM (SELECT provider, external_id FROM game_external_refs GROUP BY 1,2 HAVING count(*) > 1) d`)) === 0);
    check('I5 Game: COMMITTED operasyonların karar sürümü ≥ 1 ve ABORTED nedeni dolu', (await sqlInt('game', `SELECT count(*) FROM game_identity_operations WHERE (state='COMMITTED' AND decision_version IS NULL) OR (state='ABORTED' AND abort_reason IS NULL)`)) === 0);
    const decided = await sql('game', `SELECT operation_id || '|' || state FROM game_identity_operations WHERE state IN ('COMMITTED','ABORTED')`);
    let divergent = 0;
    for (const line of decided.split('\n').filter(Boolean)) {
      const [opId, state] = line.split('|');
      for (const p of ALL_PARTICIPANTS) {
        const local = await localState(p, opId);
        if (local !== '' && local !== state) divergent++;
      }
    }
    check('I6 hiçbir katılımcının yerel kararı Game kararıyla çelişmez', divergent === 0, String(divergent));
    check('I7 Game: audit kayıtları yalnız COMMITTED operasyonlar kadar (ABORTED için yok)', (await sqlInt('game', `SELECT count(*) FROM game_identity_audits`)) === (await sqlInt('game', `SELECT count(*) FROM game_identity_operations WHERE state='COMMITTED'`)));
  });
}

// Yükseltme doğrulaması: servis, Flyway `target` ile GAME-26 öncesi son sürüme kadar migrate edilir (kalan migration'lar uygulanmaz),
// örnek veri eklenir, süreç durdurulur; sonra hedefsiz yeniden başlatılır ve kalan (GAME-26) migration'lar uygulanır.
// Flyway, uygulanmış migration'ların sağlama toplamını doğrular; bu yüzden eski dosyalar değişmişse başlatma başarısız olur.
const UPGRADE = {
  game: { before: 176, after: 177, sample: "INSERT INTO games(id,title,normalized_title,origin,game_type,metadata_completeness,created_at,updated_at) VALUES ('11111111-1111-4111-8111-111111111111','Yükseltme oyunu','yukseltme oyunu','INTERNAL','MAIN_GAME','PARTIAL',now(),now())",
    keep: "SELECT count(*) FROM games WHERE id='11111111-1111-4111-8111-111111111111'", tables: ['game_identity_operations', 'game_identity_operation_participants'] },
  library: { before: 43, after: 44, sample: "INSERT INTO library_entries(id,user_id,game_id) VALUES ('22222222-2222-4222-8222-222222222222','33333333-3333-4333-8333-333333333333','44444444-4444-4444-8444-444444444444')",
    keep: "SELECT count(*) FROM library_entries WHERE id='22222222-2222-4222-8222-222222222222'", tables: ['game_identity_operations'] },
  review: { before: 60, after: 197, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
  community: { before: 182, after: 183, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
  content: { before: 109, after: 198, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
  event: { before: 117, after: 118, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
  lfp: { before: 141, after: 142, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
  performance: { before: 25, after: 26, sample: null, keep: "SELECT count(*) FROM flyway_schema_history WHERE success", tables: ['game_identity_operations'] },
};
async function groupUpgrade() {
  section('J. Migration yükseltme: GAME-26 öncesi şemadan güncele (Flyway target + örnek veri + sağlama toplamı)');
  await asClass('altyapı', async () => {
    for (const [service, plan] of Object.entries(UPGRADE)) {
      const db = `${service}_up`;
      await run('docker', ['exec', dbId, 'psql', '-U', 'fixture', '-d', 'postgres', '-c', `CREATE DATABASE ${db}`]);
      const dbName = { DB_GAME_NAME: db, DB_LIBRARY_NAME: db, DB_REVIEW_NAME: db, DB_COMMUNITY_NAME: db, DB_CONTENT_NAME: db, DB_EVENT_NAME: db, DB_LFP_NAME: db, DB_PERFORMANCE_NAME: db };
      const port = await freePort();
      const query = statement => run('docker', ['exec', dbId, 'psql', '-U', 'fixture', '-d', db, '-v', 'ON_ERROR_STOP=1', '-tA', '-c', statement]);
      const start = async extra => {
        const running = spawnJava(service, { ...baseEnv, ...dbName, ...(service === 'game' ? {} : {}) }, [...extra, '--ltz.game.rating.sync.enabled=false'], port);
        processes[`up-${service}`] = running;
        await waitFor(async () => {
          if (running.failed || running.child.exitCode !== null) throw new Error(`${service} yükseltme başlatması başarısız: ${running.output.slice(-1500)}`);
          try { return (await fetch(`http://127.0.0.1:${port}/actuator/health`, { signal: AbortSignal.timeout(2000) })).status === 200; } catch { return false; }
        }, `${service} up`, 180000);
      };
      await start([`--spring.flyway.target=${plan.before}`]);
      await kill(`up-${service}`);
      const versionBefore = Number(await query("SELECT max(version::int) FROM flyway_schema_history WHERE success"));
      check(`J1 ${service}: GAME-26 öncesi şema V${plan.before} (başlangıç sürümü)`, versionBefore === plan.before, String(versionBefore));
      check(`J1 ${service}: yeni katılımcı/koordinatör tablosu henüz yok`, (await query(`SELECT count(*) FROM information_schema.tables WHERE table_name = '${plan.tables[0]}'`)) === '0');
      if (plan.sample) await query(plan.sample);
      const checksums = await query("SELECT version || ':' || checksum FROM flyway_schema_history WHERE success ORDER BY installed_rank");
      const keepBefore = await query(plan.keep);
      await start([]);
      const versionAfter = Number(await query("SELECT max(version::int) FROM flyway_schema_history WHERE success"));
      check(`J2 ${service}: yükseltme sonrası V${plan.after} uygulandı, Flyway doğrulaması ve ORM validate ile servis açıldı`, versionAfter === plan.after, String(versionAfter));
      const checksumsAfter = await query("SELECT version || ':' || checksum FROM flyway_schema_history WHERE success ORDER BY installed_rank");
      check(`J3 ${service}: eski migration sağlama toplamları değişmedi`, checksumsAfter.startsWith(checksums), '');
      check(`J3 ${service}: örnek veri korundu`, (await query(plan.keep)) === keepBefore || plan.sample === null, `${keepBefore} -> ${await query(plan.keep)}`);
      check(`J4 ${service}: yeni tablolar oluştu`, (await Promise.all(plan.tables.map(t => query(`SELECT count(*) FROM information_schema.tables WHERE table_name = '${t}'`)))).every(c => c === '1'));
      check(`J4 ${service}: sürüm numaraları tekil, başarısız migration yok`, (await query("SELECT count(*) FROM (SELECT version FROM flyway_schema_history WHERE version IS NOT NULL GROUP BY version HAVING count(*) > 1) d")) === '0' && (await query('SELECT count(*) FROM flyway_schema_history WHERE NOT success')) === '0');
      check(`J4 ${service}: yeni tablolarda PK/CHECK kısıtları var`, Number(await query(`SELECT count(*) FROM information_schema.table_constraints WHERE table_name IN (${plan.tables.map(t => `'${t}'`).join(',')}) AND constraint_type IN ('PRIMARY KEY','CHECK')`)) >= plan.tables.length);
      await kill(`up-${service}`);
    }
  });
}

// ---------------------------------------------------------------------------------------------------- temizlik ve ana akış
async function cleanup() {
  const failures = [];
  for (const key of Object.keys(processes)) { try { await kill(key); } catch { failures.push(key); } }
  for (const p of Object.values(proxies)) { try { await p.close(); } catch { failures.push('proxy'); } }
  for (const id of [...owned].reverse()) {
    try {
      const actual = await run('docker', ['inspect', '--format', `{{ index .Config.Labels "${LABEL_KEY}" }}`, id]);
      if (actual !== label) throw new Error('ownership mismatch');
      await run('docker', ['rm', '-f', '-v', id]);
    } catch { failures.push('container'); }
  }
  log(`[CLEANUP] süreç/vekil/konteyner temizliği: hata=${failures.length}`);
  return failures.length;
}


async function execute() {
  await setup();
  section('Hesaplar (gerçek kayıt + SMTP doğrulama + login)');
  await asClass('gerçek-login', async () => {
    await register('admin', ['ADMIN']);
    await register('userA');
    await register('userB');
    check('H0 admin, userA ve userB hesapları gerçek akışla oluşturuldu ve oturum açtı', accounts.admin?.token && accounts.userA?.token && accounts.userB?.token);
  });
  const table = { auth: groupAuth, services: groupServices, success: groupSuccess, reject: groupReject, failures: groupFailures, crash: groupCrash,
    concurrency: groupConcurrency, flag: groupFlag, integrity: groupIntegrity, upgrade: groupUpgrade };
  for (const group of GROUPS) {
    if (!wants(group)) continue;
    try { await table[group](); }
    catch (error) { check(`${group}: grup hatasız tamamlandı`, false, scrub(error.stack || error.message)); }
  }
}

let exitCode = 0;
try { await execute(); }
catch (error) { log('KOŞUCU HATASI: ' + scrub(error.stack || error.message)); results.push({ name: 'koşucu', ok: false, detail: scrub(error.message), category: 'koşucu' }); }
finally {
  const failed = results.filter(r => !r.ok);
  const byCategory = {};
  for (const r of results) { const c = byCategory[r.category] ??= { pass: 0, fail: 0 }; r.ok ? c.pass++ : c.fail++; }
  log('\n== ÖZET');
  for (const [name, c] of Object.entries(byCategory)) log(`  [${name}] ${c.pass} PASS, ${c.fail} FAIL`);
  log(`TOPLAM: ${results.length - failed.length}/${results.length} PASS`);
  for (const f of failed) log(`  FAIL [${f.category}] ${f.name} :: ${f.detail}`);
  const cleanupFailures = await cleanup();
  exitCode = failed.length || cleanupFailures ? 1 : 0;
  process.exitCode = exitCode;
}
