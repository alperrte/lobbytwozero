#!/usr/bin/env node
/**
 * LTZ test verisini (GitHub Releases: test-data-v1) Docker'daki yerel geliştirme veritabanlarına aktarır.
 *
 *   node insert.mjs                 # indir (yoksa), doğrula, aktar
 *   node insert.mjs --replace       # veritabanında kendi kayıtların varken de üzerine yaz
 *   node insert.mjs --file <tar>    # elle indirilmiş paketi kullan
 *   node insert.mjs --dry-run       # yalnız doğrula ve yapılacakları yaz
 *
 * Ne yapar: paketi SHA-256 ile doğrular, migration sürümlerini denetler, servisleri durdurur, her veritabanını silip
 * paketteki dökümden yeniden kurar, örnek hesaplara DEV_ACCOUNTS_PASSWORD parolasını verir, servisleri yeniden açar ve
 * geliştirme hesaplarını (ops/dev.mjs accounts) yeniden kurar. Parola veya başka gizli değer ekrana yazılmaz.
 */
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { createWriteStream, existsSync, readFileSync } from "node:fs";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { createInterface } from "node:readline/promises";
import { Readable } from "node:stream";
import { pipeline } from "node:stream/promises";
import { fileURLToPath } from "node:url";
import { assertNodeSupported, hashPassword, parseDevEnv, sqlLiteral, validateConfig } from "./ops/dev.mjs";
import { assertDownloadUrl } from "./ops/game-catalog-import.mjs";
import { readTar } from "./ops/test-data/tar.mjs";

const root = path.dirname(fileURLToPath(import.meta.url));
export const REPO_MANIFEST = path.join(root, "ops/test-data.manifest.json");
export const CACHE_DIRECTORY = path.join(root, "test-data");
export const PROJECTS = ["ltz-dev", "ltz-testdata"];
export const KNOWN_DATABASES = ["auth_db", "user_db", "mail_db", "game_db", "library_db", "review_db", "social_db", "messaging_db", "lfp_db",
  "community_db", "content_db", "event_db", "hardware_db", "recommendation_db", "performance_db", "admin_db", "notification_db"];
export const MAX_PACKAGE_BYTES = 512 * 1024 * 1024;
export const USAGE = "Kullanım: node insert.mjs [--file <ltz-test-data-v1.tar>] [--replace] [--yes] [--dry-run]";
const START_BATCH = 5;
const START_TIMEOUT_MS = 6 * 60_000;

const sha256 = (data) => createHash("sha256").update(data).digest("hex");

export function parseInsertArgs(argv) {
  const options = { file: null, replace: false, yes: false, dryRun: false, project: "ltz-dev", help: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--file" && argv[i + 1]) options.file = path.resolve(argv[++i]);
    else if (arg === "--project" && argv[i + 1]) options.project = argv[++i];
    else if (arg === "--replace") options.replace = true;
    else if (arg === "--yes" || arg === "-y") options.yes = true;
    else if (arg === "--dry-run") options.dryRun = true;
    else if (arg === "--help" || arg === "-h") options.help = true;
    else throw new Error(`Bilinmeyen seçenek: ${arg}\n${USAGE}`);
  }
  if (!PROJECTS.includes(options.project)) throw new Error(`--project yalnız ${PROJECTS.join(" veya ")} olabilir`);
  return options;
}

export function validateRepoManifest(manifest) {
  if (manifest?.format !== 1 || !/^ltz-test-data-v\d+\.tar$/.test(manifest.file ?? "") || !/^[0-9a-f]{64}$/.test(manifest.sha256 ?? "")
    || !Number.isSafeInteger(manifest.bytes) || manifest.bytes <= 0 || manifest.bytes > MAX_PACKAGE_BYTES) {
    throw new Error("ops/test-data.manifest.json geçersiz");
  }
  assertDownloadUrl(manifest.url);
  return manifest;
}

/** Paketi (tar Buffer) depo manifestine göre doğrular; iç manifesti ve dökümleri döndürür. */
export function verifyPackage(buffer, repoManifest) {
  if (buffer.length !== repoManifest.bytes || sha256(buffer) !== repoManifest.sha256) {
    throw new Error("Paket doğrulanamadı: boyut veya SHA-256 ops/test-data.manifest.json ile uyuşmuyor");
  }
  const files = readTar(buffer);
  const manifest = JSON.parse(files.get("manifest.json")?.toString("utf8") ?? "null");
  if (manifest?.format !== 1 || manifest.name !== "ltz-test-data" || typeof manifest.databases !== "object") throw new Error("Paket manifesti geçersiz");
  if (!/^[a-z0-9.-]+$/.test(manifest.mockDomain ?? "") || !Array.isArray(manifest.gameIds)) throw new Error("Paket manifesti geçersiz");
  for (const [db, entry] of Object.entries(manifest.databases)) {
    if (!KNOWN_DATABASES.includes(db) || entry.file !== `${db}.dump`) throw new Error(`Pakette beklenmeyen veritabanı: ${db}`);
    const data = files.get(entry.file);
    if (!data || data.length !== entry.bytes || sha256(data) !== entry.sha256) throw new Error(`Paketteki ${entry.file} bozuk`);
  }
  for (const id of manifest.gameIds) if (!/^[0-9a-f-]{36}$/.test(id)) throw new Error("Paket manifesti geçersiz (oyun kimliği)");
  return { manifest, files };
}

/** Manifestteki örnek giriş adreslerini rol sırasıyla satıra çevirir (adres dışında bir şey yazılmaz). */
export function sampleLoginLines(sampleLogins = {}) {
  const order = ["PLAYER", "CONTENT_CREATOR", "MODERATOR", "ADMIN"];
  return order.filter((role) => /^[a-z0-9_.+-]+@[a-z0-9.-]+$/.test(sampleLogins[role] ?? "")).map((role) => `${role.padEnd(16)} ${sampleLogins[role]}`);
}

export const serviceForDatabase = (db) => db.replace(/_db$/, "-service");

/** Depodaki migration'lardan eski bir şemayla açılamayacak (döküm daha yeni) veritabanlarını listeler. */
export function incompatibleDatabases(manifest, latestByDb) {
  return Object.entries(manifest.databases)
    .filter(([db, entry]) => entry.flywayVersion > (latestByDb[db] ?? 0))
    .map(([db, entry]) => `${db} (döküm V${entry.flywayVersion}, depo V${latestByDb[db] ?? 0})`);
}

async function latestMigrations(databases) {
  const result = {};
  for (const db of databases) {
    const dir = path.join(root, "backend/services", serviceForDatabase(db), "src/main/resources/db/migration");
    const names = existsSync(dir) ? await fs.readdir(dir) : [];
    const versions = names.map((name) => /^V(\d+)__/.exec(name)).filter(Boolean).map((match) => Number(match[1]));
    result[db] = versions.length ? Math.max(...versions) : 0;
  }
  return result;
}

/** Servisleri açılış sırasına koyar: önce Auth ve User, en son gateway. */
export function startOrder(names) {
  const rank = (name) => (/-auth-service-/.test(name) ? 0 : /-user-service-/.test(name) ? 1 : /-api-gateway-/.test(name) ? 3 : 2);
  return [...names].sort((a, b) => rank(a) - rank(b) || a.localeCompare(b));
}

export function devPassword(env = process.env, envFile = path.join(root, ".env.dev")) {
  const fromFile = existsSync(envFile) ? parseDevEnv(readFileSync(envFile, "utf8")) : {};
  const config = {
    password: env.DEV_ACCOUNTS_PASSWORD ?? fromFile.DEV_ACCOUNTS_PASSWORD,
    domain: env.DEV_ACCOUNTS_DOMAIN ?? fromFile.DEV_ACCOUNTS_DOMAIN ?? "ltz.com",
  };
  validateConfig(config);
  return config;
}

export async function downloadPackage(manifest, directory = CACHE_DIRECTORY, fetchImpl = fetch) {
  await fs.mkdir(directory, { recursive: true });
  const target = path.join(directory, manifest.file);
  const partial = `${target}.part`;
  let url = manifest.url;
  for (let hop = 0; hop <= 5; hop++) {
    assertDownloadUrl(url);
    const response = await fetchImpl(url, { redirect: "manual", signal: AbortSignal.timeout(30 * 60_000) });
    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get("location");
      if (!location) throw new Error("Yönlendirme adresi yok");
      url = new URL(location, url).toString();
      continue;
    }
    if (!response.ok || !response.body) throw new Error(`Paket indirilemedi (HTTP ${response.status}). Elle indirip --file ile verin: ${manifest.url}`);
    let received = 0;
    async function* limited(stream) {
      for await (const chunk of stream) {
        received += chunk.length;
        if (received > manifest.bytes) throw new Error("Paket beklenenden büyük");
        yield chunk;
      }
    }
    try {
      await pipeline(Readable.fromWeb(response.body), limited, createWriteStream(partial));
    } catch (error) {
      await fs.rm(partial, { force: true });
      throw error;
    }
    await fs.rename(partial, target);
    return target;
  }
  throw new Error("Çok fazla yönlendirme");
}

// ---------- Docker ----------

function docker(args, input) {
  const result = spawnSync("docker", args, { input, encoding: "utf8", maxBuffer: 64 * 1024 * 1024 });
  if (result.error) throw new Error("Docker çalıştırılamadı; Docker Desktop açık mı?");
  if (result.status !== 0) throw new Error(`docker ${args[0]}: ${(result.stderr || result.stdout || "").trim().slice(0, 1000)}`);
  return result.stdout;
}

const psql = (container, db, sql) =>
  docker(["exec", "-i", container, "sh", "-c", `psql -X -q -At -U "$POSTGRES_USER" -d ${db} -v ON_ERROR_STOP=1`], sql).trim();

function assertPostgres(project) {
  const container = `${project}-postgres-1`;
  const result = spawnSync("docker", ["inspect", "--format", "{{.State.Running}}|{{json .Config.Labels}}", container], { encoding: "utf8" });
  if (result.status !== 0) throw new Error(`${container} bulunamadı. Önce projeyi açın: node start.mjs`);
  const [running, labels] = result.stdout.trim().split("|");
  const parsed = JSON.parse(labels);
  if (parsed["com.docker.compose.project"] !== project || parsed["com.docker.compose.service"] !== "postgres") {
    throw new Error(`${container} beklenen Compose konteyneri değil`);
  }
  if (running !== "true") throw new Error(`${container} çalışmıyor. Önce projeyi açın: node start.mjs`);
  return container;
}

function runningServices(project) {
  return docker(["ps", "--filter", `label=com.docker.compose.project=${project}`, "--format", "{{.Names}}"])
    .split(/\r?\n/)
    .filter((name) => name.startsWith(`${project}-`) && /^([a-z]+-service|api-gateway)-\d+$/.test(name.slice(project.length + 1)));
}

const databaseExists = (container, db) => psql(container, "postgres", `select count(*) from pg_database where datname = '${db}';`) === "1";

/** Hedefte paket dışı (kendi) hesap var mı, paket zaten yüklü mü? */
function targetState(container, devDomain, mockDomain) {
  if (!databaseExists(container, "auth_db") || psql(container, "auth_db", "select to_regclass('public.accounts') is not null;") !== "t") {
    return { own: 0, mock: 0 };
  }
  const [own, mock] = psql(container, "auth_db", `select count(*) filter (where status <> 'DELETED' and email not like ${sqlLiteral(`%@${devDomain}`)} and email not like ${sqlLiteral(`%@${mockDomain}`)}),
    count(*) filter (where email like ${sqlLiteral(`%@${mockDomain}`)}) from accounts;`).split("|").map(Number);
  return { own, mock };
}

function hasAllGames(container, gameIds) {
  if (!databaseExists(container, "game_db") || psql(container, "game_db", "select to_regclass('public.games') is not null;") !== "t") return false;
  const ids = gameIds.map((id) => sqlLiteral(id)).join(",");
  return Number(psql(container, "game_db", `select count(*) from games where id in (${ids});`)) === gameIds.length;
}

const COUNT_SQL = `select coalesce(json_object_agg(tablename, (xpath('/row/c/text()',
  query_to_xml(format('select count(*) as c from public.%I', tablename), false, true, '')))[1]::text::bigint), '{}')
  from pg_tables where schemaname = 'public';`;

function restoreDatabase(container, db, file) {
  const remote = `/tmp/ltz-insert-${db}.dump`;
  psql(container, "postgres", `drop database if exists ${db} with (force);\ncreate database ${db};`);
  docker(["cp", file, `${container}:${remote}`]);
  try {
    docker(["exec", container, "sh", "-c", `pg_restore -U "$POSTGRES_USER" -d ${db} --no-owner --no-privileges --exit-on-error --single-transaction ${remote}`]);
  } finally {
    docker(["exec", container, "rm", "-f", remote]);
  }
}

function setPasswords(container, mockDomain, password) {
  const ids = psql(container, "auth_db", `select id from accounts where email like ${sqlLiteral(`%@${mockDomain}`)} order by id;`).split(/\r?\n/).filter(Boolean);
  if (!ids.length) return 0;
  const values = ids.map((id) => `(${sqlLiteral(id)}::uuid, ${sqlLiteral(hashPassword(password))})`).join(",\n");
  psql(container, "auth_db", `update accounts a set password_hash = v.hash from (values ${values}) as v(id, hash) where a.id = v.id;`);
  return ids.length;
}

async function waitStarted(names, since) {
  const deadline = Date.now() + START_TIMEOUT_MS;
  const pending = new Set(names);
  while (pending.size && Date.now() < deadline) {
    for (const name of [...pending]) {
      const logs = spawnSync("docker", ["logs", "--since", since, name], { encoding: "utf8", maxBuffer: 32 * 1024 * 1024 });
      if (/Started \S+ in /.test(`${logs.stdout}${logs.stderr}`)) pending.delete(name);
    }
    if (pending.size) await new Promise((resolve) => setTimeout(resolve, 3000));
  }
  if (pending.size) throw new Error(`Şu servisler ${START_TIMEOUT_MS / 60_000} dakikada açılmadı: ${[...pending].join(", ")} (docker logs <ad> ile bakın)`);
}

async function startServices(names) {
  const ordered = startOrder(names);
  for (let i = 0; i < ordered.length; i += START_BATCH) {
    const batch = ordered.slice(i, i + START_BATCH);
    const since = new Date(Date.now() - 1000).toISOString();
    docker(["start", ...batch]);
    process.stdout.write(`  … ${batch.map((name) => name.replace(/^ltz-[a-z]+-|-\d+$/g, "")).join(", ")}`);
    await waitStarted(batch, since);
    process.stdout.write(" ✓\n");
  }
}

async function confirm(question) {
  const rl = createInterface({ input: process.stdin, output: process.stdout });
  try {
    return /^(e|evet|y|yes)$/i.test((await rl.question(question)).trim());
  } finally {
    rl.close();
  }
}

// ---------- akış ----------

export async function main(argv = process.argv.slice(2)) {
  const options = parseInsertArgs(argv);
  if (options.help) {
    console.log(USAGE);
    return;
  }
  assertNodeSupported();
  const repoManifest = validateRepoManifest(JSON.parse(await fs.readFile(REPO_MANIFEST, "utf8")));
  const config = devPassword();

  let file = options.file ?? path.join(CACHE_DIRECTORY, repoManifest.file);
  if (!existsSync(file)) {
    if (options.file) throw new Error(`Dosya bulunamadı: ${file}`);
    console.log(`▶ Paket indiriliyor (${(repoManifest.bytes / 1024 / 1024).toFixed(1)} MB)`);
    file = await downloadPackage(repoManifest);
  }
  const stat = await fs.stat(file);
  if (stat.size > MAX_PACKAGE_BYTES) throw new Error("Paket boyut sınırını aşıyor");
  const { manifest, files } = verifyPackage(await fs.readFile(file), repoManifest);
  console.log(`✓ Paket doğrulandı: ${path.basename(file)} (${Object.keys(manifest.databases).length} veritabanı, ${manifest.accounts} hesap)`);

  const incompatible = incompatibleDatabases(manifest, await latestMigrations(Object.keys(manifest.databases)));
  if (incompatible.length) throw new Error(`Paket bu koddan daha yeni bir şemayla alınmış; önce projeyi güncelleyin: ${incompatible.join(", ")}`);

  const container = assertPostgres(options.project);
  const state = targetState(container, config.domain, manifest.mockDomain);
  if (state.own > 0 && !options.replace) {
    throw new Error(`Veritabanında ${state.own} kendi hesabınız var; aktarım tüm verileri siler. Yine de yapmak için: node insert.mjs --replace`);
  }
  const keepGames = hasAllGames(container, manifest.gameIds);
  const databases = Object.keys(manifest.databases).filter((db) => !(db === "game_db" && keepGames));
  const services = runningServices(options.project);

  console.log(`\nYapılacaklar (${options.project}):`);
  console.log(`  - ${databases.length} veritabanı silinip paketten kurulacak: ${databases.join(", ")}`);
  if (keepGames) console.log("  - game_db korunacak (paketteki oyunların hepsi zaten yüklü)");
  if (state.mock) console.log(`  - önceki test verisi (${state.mock} örnek hesap) yenilenecek`);
  console.log(`  - ${services.length ? `${services.length} servis durdurulup yeniden açılacak` : "servisler kapalı; yığın açılınca veriyi görür"}`);
  if (options.dryRun) {
    console.log("\n(--dry-run: hiçbir şey değişmedi)");
    return;
  }
  if (!options.yes) {
    if (!process.stdin.isTTY) throw new Error("Onay alınamıyor (etkileşimsiz oturum); --yes ile çalıştırın");
    if (!(await confirm("\nBu veritabanlarındaki mevcut veriler silinecek. Devam edilsin mi? (e/H) "))) {
      console.log("İptal edildi.");
      return;
    }
  }

  if (services.length) {
    console.log("\n▶ Servisler durduruluyor");
    docker(["stop", ...services]);
  }
  const work = await fs.mkdtemp(path.join(os.tmpdir(), "ltz-insert-"));
  try {
    console.log("▶ Veritabanları kuruluyor");
    for (const db of databases) {
      const local = path.join(work, `${db}.dump`);
      await fs.writeFile(local, files.get(manifest.databases[db].file));
      restoreDatabase(container, db, local);
      const actual = JSON.parse(psql(container, db, COUNT_SQL));
      const different = Object.entries(manifest.databases[db].tables).filter(([table, count]) => actual[table] !== count).map(([table]) => table);
      if (different.length) throw new Error(`${db}: satır sayıları uyuşmuyor (${different.join(", ")})`);
      console.log(`  ✓ ${db}`);
    }
  } finally {
    await fs.rm(work, { recursive: true, force: true });
  }
  console.log(`▶ Örnek hesaplara parola veriliyor`);
  const accounts = setPasswords(container, manifest.mockDomain, config.password);
  console.log(`  ✓ ${accounts} hesap (parola: DEV_ACCOUNTS_PASSWORD)`);

  if (services.length) {
    console.log("▶ Servisler açılıyor");
    await startServices(services);
    if (options.project === "ltz-dev") {
      console.log("▶ Geliştirme hesapları kuruluyor (node ops/dev.mjs accounts)");
      const seed = spawnSync(process.execPath, [path.join(root, "ops/dev.mjs"), "accounts"], { stdio: "inherit", cwd: root });
      if (seed.status !== 0) console.log("  ! Geliştirme hesapları kurulamadı; elle çalıştırın: node ops/dev.mjs accounts");
    }
  } else if (options.project === "ltz-dev") {
    console.log("\nYığını açın (node start.mjs); geliştirme hesapları açılışta yeniden kurulur.");
  }
  console.log(`\n✓ Test verisi yüklendi. Örnek hesaplar (parola: DEV_ACCOUNTS_PASSWORD):`);
  for (const line of sampleLoginLines(manifest.sampleLogins)) console.log(`  ${line}`);
  console.log("  Ayrıntı: KULLANIM.md");
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch((error) => {
    console.error(`✗ ${error.message}`);
    process.exitCode = 1;
  });
}
