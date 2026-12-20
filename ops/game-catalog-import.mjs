import fs from 'node:fs/promises';
import { createReadStream, createWriteStream } from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const manifestPath = path.join(root, 'ops/game-catalog.manifest.json');
const migrationDirectory = path.join(root, 'backend/services/game-service/src/main/resources/db/migration');
export const POSTGRES_CONTAINER = 'ltz-dev-postgres-1';
export const GAME_CONTAINER = 'ltz-dev-game-service-1';
export const DATABASE = 'game_db';
export const DUMP_FILE = 'ltz-game-catalog.dump';
/**
 * Dağıtılan iki katalog: `full` (tüm oyunlar, ~190 MB) ve `test` (100 oyunluk küçük döküm; `node start.mjs` varsayılanı).
 * Her biri kendi manifestini ve dosya adını taşır; ikisi aynı klasörde yan yana durabilir.
 */
export const CATALOGS = {
  full: { manifest: manifestPath, file: DUMP_FILE },
  test: { manifest: path.join(root, 'ops/game-catalog-test.manifest.json'), file: 'ltz-game-catalog-100.dump' }
};
const remote = '/tmp/ltz-game-catalog-restore.dump';
export const MODES = ['export', 'download', 'verify', 'import', 'manifest'];
/** Klasör verilmezse dump burada aranır/yazılır (depo kökü; *.dump Git'e girmez). */
export const DEFAULT_DIRECTORY = path.join(root, 'game-catalog-dump');
export const REPLACE = '--replace';
export const USAGE = 'Kullanım: node ops/game-catalog-import.mjs export|download|verify|import [klasör] [--replace] [--catalog=full|test]  (klasör verilmezse game-catalog-dump)\n' +
  '          node ops/game-catalog-import.mjs manifest <dump-dosyası> --catalog=full|test [--url=<GitHub Release adresi>]';
/** `manifest` kipinin dump'ı açtığı geçici konteynerin imajı (Compose'taki Postgres ile aynı). */
export const PROBE_IMAGE = 'postgres:17-alpine';
export const MAX_DOWNLOAD_BYTES = 4 * 1024 ** 3;
export const ALLOWED_HOSTS = ['github.com', 'objects.githubusercontent.com', 'release-assets.githubusercontent.com'];
/** Hesap kimliği taşıyabilecek tablolar: doluysa dışa aktarma reddedilir (katalog dışı, kişisel veri). */
export const ACCOUNT_DATA_TABLES = ['game_developer_grants', 'game_developer_feedback', 'game_admin_audits', 'game_identity_audits',
  'game_account_erasure_context', 'game_developer_contents', 'game_developer_media', 'game_update_notes', 'game_rating_projection'];

/**
 * Dump'a VERİSİ konmayan tablolar (şema kalır). Fiyat satırları ömürleri dolunca (sıcak ≈1 sa, soğuk ≈24 sa) zaten gizlenir ve dağıtım anında bayattır; veritabanının
 * yaklaşık yarısıdır ve dump'ı gereksiz büyütür. Servis açılışta fiyatları kendisi yeniden doldurur. Manifestte bu tabloların sayısı 0 yazılır.
 */
export const EXCLUDED_DATA_TABLES = ['game_price_quotes', 'game_price_refresh_state'];

/** pg_dump için veri dışlama bayrakları. */
export function excludeDataFlags(tables = EXCLUDED_DATA_TABLES) {
  return tables.map(name => `--exclude-table-data=${name}`).join(' ');
}

/** Dump'ta verisi olmayan tabloların manifest sayısı 0'dır (içe aktarma sonrası doğrulama dump'ın gerçek içeriğiyle karşılaştırılır). */
export function dumpedCounts(tables) {
  return { ...tables, ...Object.fromEntries(EXCLUDED_DATA_TABLES.map(name => [name, 0])) };
}

/** Docker çıktısından yalnız araç hata/özet satırlarını süzer (ayrıntı/ENV sızdırmaz). */
export function importSummary(output) {
  return output.split(/\r?\n/)
    .filter(line => /^(GAME_CATALOG_[A-Z_]+ |pg_dump: error|pg_restore: error|ERROR: |FATAL: )/.test(line)).join('\n');
}

function docker(args, input) {
  const result = spawnSync('docker', args, { encoding: 'utf8', maxBuffer: 64_000_000, input });
  if (result.status !== 0) {
    const summary = importSummary(result.stdout + '\n' + result.stderr);
    throw new Error('Docker işlemi başarısız: ' + args.slice(0, 2).join(' ') + (summary ? '\n' + summary : ''));
  }
  return result.stdout.trim();
}

/** Konteyner içinde psql çalıştırır; kullanıcı adı konteynerin kendi ortamından gelir (ENV dosyası okunmaz). */
function psql(sql, database = DATABASE) {
  return docker(['exec', '-i', POSTGRES_CONTAINER, 'sh', '-c', `psql -U "$POSTGRES_USER" -d ${database} -At -v ON_ERROR_STOP=1`], sql);
}

/** `--ad=değer` biçimindeki seçeneği listeden çıkarır; yoksa `undefined`. */
function takeOption(rest, name) {
  const index = rest.findIndex(arg => arg.startsWith(`--${name}=`));
  return index < 0 ? undefined : rest.splice(index, 1)[0].slice(name.length + 3);
}

/**
 * `<kip> [klasör] [--replace] [--catalog=full|test]` argümanlarını doğrular; klasör verilmezse game-catalog-dump; `--replace` yalnız
 * import ile geçerlidir. `manifest <dump> --catalog=… [--url=…]` kipi dump dosyasını ister; klasör almaz.
 */
export function parseArguments(argv) {
  const rest = [...argv];
  const mode = rest.shift();
  const catalog = takeOption(rest, 'catalog') ?? (mode === 'manifest' ? undefined : 'full');
  if (!Object.hasOwn(CATALOGS, catalog ?? '')) throw new Error(USAGE);
  if (mode === 'manifest') {
    const url = takeOption(rest, 'url') ?? null;
    if (rest.length !== 1 || rest[0].startsWith('--')) throw new Error(USAGE);
    if (url !== null) assertDownloadUrl(url);
    return { mode, file: path.resolve(rest[0]), catalog, url };
  }
  const replace = rest.at(-1) === REPLACE && mode === 'import' ? Boolean(rest.pop()) : false;
  if (!MODES.includes(mode) || rest.length > 1 || rest[0]?.startsWith('--')) throw new Error(USAGE);
  return { mode, directory: rest.length ? path.resolve(rest[0]) : DEFAULT_DIRECTORY, replace, catalog };
}

export async function sha256File(file) {
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(file)) hash.update(chunk);
  return hash.digest('hex');
}

/** Yalnız ltz-dev Compose yığınındaki beklenen servis konteyneri kullanılabilir (etiketlere bakılır; ENV okunmaz). */
export function assertComposeContainer(labels, service) {
  if (labels['com.docker.compose.project'] !== 'ltz-dev' || labels['com.docker.compose.service'] !== service) {
    throw new Error('Yalnız ltz-dev ' + service + ' konteyneri kullanılabilir');
  }
}

export function assertDownloadUrl(value) {
  let url;
  try { url = new URL(value); } catch { throw new Error('İndirme adresi geçersiz'); }
  if (url.protocol !== 'https:' || !ALLOWED_HOSTS.includes(url.hostname)) throw new Error('İndirme adresi izinli GitHub sunucularından biri olmalı (https)');
}

/** Manifestin biçimini doğrular; geçersizse nedenini söyleyen hata fırlatır. Dosya adı seçilen kataloğunkiyle aynı olmalıdır. */
export function validateManifest(manifest, catalog = 'full') {
  const fail = reason => { throw new Error('Manifest geçersiz: ' + reason); };
  if (!manifest || manifest.format !== 1) fail('format');
  if (manifest.file !== CATALOGS[catalog].file) fail('file');
  if (!/^[0-9a-f]{64}$/.test(manifest.sha256 ?? '')) fail('sha256');
  if (!Number.isInteger(manifest.bytes) || manifest.bytes <= 0 || manifest.bytes > MAX_DOWNLOAD_BYTES) fail('bytes');
  if (!Number.isInteger(manifest.flywayVersion) || manifest.flywayVersion < 31) fail('flywayVersion');
  if (!manifest.tables || !(manifest.tables.games > 0)) fail('tables.games');
  if (manifest.excludedDataTables !== undefined) {
    if (!Array.isArray(manifest.excludedDataTables) || manifest.excludedDataTables.some(name => !EXCLUDED_DATA_TABLES.includes(name))) fail('excludedDataTables');
    if (manifest.excludedDataTables.some(name => manifest.tables[name] !== 0)) fail('excludedDataTables sayıları 0 olmalı');
  }
  if (manifest.url !== null && manifest.url !== undefined) assertDownloadUrl(manifest.url);
  return manifest;
}

export async function readManifest(catalog = 'full') {
  const file = CATALOGS[catalog].manifest;
  let text;
  try { text = await fs.readFile(file, 'utf8'); } catch { throw new Error('Manifest yok: ' + path.relative(root, file).replaceAll('\\', '/') + ' (önce export/manifest çalıştırın veya depoyu güncelleyin)'); }
  return validateManifest(JSON.parse(text), catalog);
}

/** Dump dosyasının boyutunu ve SHA-256'sını manifestle karşılaştırır. */
export async function verifyDumpFile(file, manifest) {
  let stat;
  try { stat = await fs.stat(file); } catch { throw new Error('Dump dosyası bulunamadı: ' + file + ' (dosyayı bu klasöre koyun veya manifesttaki adresten indirin)'); }
  if (stat.size !== manifest.bytes || await sha256File(file) !== manifest.sha256) throw new Error('Dump bütünlüğü doğrulanamadı: ' + path.basename(file));
}

/** Depodaki en yeni Game migration sürümü (dosya adlarından). */
export function latestMigration(fileNames) {
  const versions = fileNames.map(name => /^V(\d+)__/.exec(name)).filter(Boolean).map(match => Number(match[1]));
  return versions.length ? Math.max(...versions) : 0;
}

/** Dump, bu kaynak kodunun bildiğinden daha yeni bir şemayla alındıysa Flyway doğrulaması servisi açmaz; baştan reddedilir. */
export function assertCompatible(manifest, latest) {
  if (manifest.flywayVersion > latest) {
    throw new Error(`Dump V${manifest.flywayVersion} şemasıyla alınmış, bu depodaki en yeni Game migration V${latest}; önce dalı güncelleyin`);
  }
}

export function assertNoAccountData(tables) {
  const filled = ACCOUNT_DATA_TABLES.filter(name => (tables[name] ?? 0) > 0);
  if (filled.length) throw new Error('Hesap verisi içerebilecek tablolar dolu, dışa aktarılmaz: ' + filled.join(', '));
}

/** `ad=sayı` satırlarını nesneye çevirir (özel `flyway=` ve `pg=` anahtarlarını ayırır). */
export function parseCounts(output) {
  const tables = {};
  const info = {};
  for (const line of output.split(/\r?\n/)) {
    const match = /^([a-z_]+)=(\d+)$/.exec(line.trim());
    if (!match) continue;
    (match[1] === 'flyway' || match[1] === 'pg' ? info : tables)[match[1]] = Number(match[2]);
  }
  return { tables, flyway: info.flyway, postgresMajor: info.pg };
}

export const COUNT_SQL = `
select relname || '=' || (xpath('/row/c/text()', query_to_xml(format('select count(*) as c from %I', relname), false, true, '')))[1]::text
  from pg_stat_user_tables where schemaname = 'public' order by relname;
select 'flyway=' || max(version::int) from flyway_schema_history where success;
select 'pg=' || (current_setting('server_version_num')::int / 10000);
`;

export function tableCounts() {
  return parseCounts(psql(COUNT_SQL));
}

/** Manifestteki satır sayıları ile hedef veritabanını karşılaştırır; fark varsa tablo adlarını verir. */
export function compareCounts(expected, actual) {
  return Object.keys(expected).filter(name => actual[name] !== expected[name]);
}

function assertPostgres() {
  assertComposeContainer(JSON.parse(docker(['inspect', '--format', '{{json .Config.Labels}}', POSTGRES_CONTAINER])), 'postgres');
}

export async function exportCatalog(directory) {
  assertPostgres();
  const before = tableCounts();
  assertNoAccountData(before.tables);
  await fs.mkdir(directory, { recursive: true });
  docker(['exec', POSTGRES_CONTAINER, 'sh', '-c',
    `pg_dump -U "$POSTGRES_USER" -d ${DATABASE} -Fc -Z 6 --no-owner --no-privileges ${excludeDataFlags()} -f ${remote}`]);
  const target = path.join(directory, DUMP_FILE);
  try {
    docker(['cp', `${POSTGRES_CONTAINER}:${remote}`, target]);
  } finally {
    docker(['exec', POSTGRES_CONTAINER, 'rm', '-f', remote]);
  }
  const previous = await fs.readFile(manifestPath, 'utf8').then(JSON.parse, () => null);
  const stat = await fs.stat(target);
  const manifest = validateManifest({
    format: 1, createdAt: new Date().toISOString(), flywayVersion: before.flyway, postgresMajor: before.postgresMajor,
    file: DUMP_FILE, bytes: stat.size, sha256: await sha256File(target), url: previous?.url ?? null, tables: dumpedCounts(before.tables),
    excludedDataTables: EXCLUDED_DATA_TABLES
  });
  await fs.writeFile(manifestPath, JSON.stringify(manifest, null, 2) + '\n');
  console.log(`GAME_CATALOG_EXPORT_RESULT ${JSON.stringify({ file: target, bytes: manifest.bytes, sha256: manifest.sha256, games: manifest.tables.games, flyway: manifest.flywayVersion })}`);
  if (!manifest.url) console.log('GAME_CATALOG_EXPORT_NOTE dosyayı paylaşın ve manifestteki "url" alanına indirme adresini yazın (GitHub Release varlığı)');
}

/** Dump'ı manifestteki adresten indirir (yalnız izinli GitHub sunucuları, en çok 5 yönlendirme, boyut sınırı, SHA-256 doğrulaması). */
export async function download(directory, manifest, fetchImpl = fetch) {
  if (!manifest.url) throw new Error('Manifestte indirme adresi yok. Dump dosyasını (' + manifest.file + ') ' + directory + ' klasörüne elle koyun.');
  await fs.mkdir(directory, { recursive: true });
  const target = path.join(directory, manifest.file);
  const partial = target + '.part';
  let url = manifest.url;
  for (let hop = 0; hop <= 5; hop++) {
    assertDownloadUrl(url);
    const response = await fetchImpl(url, { redirect: 'manual', signal: AbortSignal.timeout(30 * 60_000) });
    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get('location');
      if (!location) throw new Error('Yönlendirme adresi yok');
      url = new URL(location, url).toString();
      continue;
    }
    if (!response.ok || !response.body) throw new Error('Dump indirilemedi (HTTP ' + response.status + ')');
    let received = 0;
    async function* limited(stream) {
      for await (const chunk of stream) {
        received += chunk.length;
        if (received > MAX_DOWNLOAD_BYTES) throw new Error('Dump boyut sınırını aştı');
        yield chunk;
      }
    }
    try {
      await pipeline(Readable.fromWeb(response.body), limited, createWriteStream(partial));
      await verifyDumpFile(partial, manifest);
    } catch (error) {
      await fs.rm(partial, { force: true });
      throw error;
    }
    await fs.rename(partial, target);
    console.log(`GAME_CATALOG_DOWNLOAD_RESULT ${JSON.stringify({ file: target, bytes: received })}`);
    return;
  }
  throw new Error('Çok fazla yönlendirme');
}

function gameServiceRunning() {
  const result = spawnSync('docker', ['inspect', '--format', '{{.State.Running}}', GAME_CONTAINER], { encoding: 'utf8' });
  return result.status === 0 && result.stdout.trim() === 'true';
}

/** game_db yoksa oluşturur; tablolar var mı ve kaç oyun var, döndürür. */
function targetState() {
  const exists = psql(`select 1 from pg_database where datname = '${DATABASE}'`, 'postgres');
  if (exists !== '1') psql(`create database ${DATABASE}`, 'postgres');
  const hasGames = psql(`select to_regclass('public.games') is not null`) === 't';
  const games = hasGames ? Number(psql('select count(*) from games')) : 0;
  return { hasTables: hasGames, games };
}

export async function importCatalog(directory, replace, manifest) {
  const file = path.join(directory, manifest.file);
  await verifyDumpFile(file, manifest);
  assertCompatible(manifest, latestMigration(await fs.readdir(migrationDirectory)));
  assertPostgres();
  if (gameServiceRunning()) throw new Error('Game servisi çalışıyor; önce durdurun: docker compose -p ltz-dev --env-file .env.dev --profile dev-mail stop game-service');
  const state = targetState();
  if (state.games > 0 && !replace) {
    console.log(`GAME_CATALOG_IMPORT_SKIPPED game_db zaten dolu (${state.games} oyun); üzerine yazmak için --replace`);
    return;
  }
  docker(['cp', file, `${POSTGRES_CONTAINER}:${remote}`]);
  try {
    docker(['exec', POSTGRES_CONTAINER, 'sh', '-c',
      `pg_restore -U "$POSTGRES_USER" -d ${DATABASE} --no-owner --no-privileges --exit-on-error --single-transaction${state.hasTables ? ' --clean --if-exists' : ''} ${remote}`]);
  } finally {
    docker(['exec', POSTGRES_CONTAINER, 'rm', '-f', remote]);
  }
  const actual = tableCounts();
  const different = compareCounts(manifest.tables, actual.tables);
  if (different.length) throw new Error('İçe aktarma sonrası satır sayıları uyuşmuyor: ' + different.join(', '));
  console.log(`GAME_CATALOG_IMPORT_RESULT ${JSON.stringify({ games: actual.tables.games, flyway: actual.flyway, replaced: state.hasTables })}`);
}

/**
 * Verilen dump için manifest üretir: dump'ı geçici bir Postgres konteynerine (port yayınlanmaz, ENV dosyası okunmaz, iş bitince
 * silinir) açar, satır sayılarını ve Flyway sürümünü okur, hesap verisi yoksa manifesti yazar. Dev veritabanına dokunmaz.
 * Release'e yüklenen dosyanın adı kataloğun dosya adıyla aynı olmalıdır (indirme o adla yazar).
 */
export async function writeManifest(file, catalog, url) {
  const stat = await fs.stat(file).catch(() => { throw new Error('Dump dosyası bulunamadı: ' + file); });
  const name = 'ltz-catalog-probe-' + process.pid;
  docker(['run', '-d', '--rm', '--name', name, '-e', 'POSTGRES_HOST_AUTH_METHOD=trust', '-e', 'POSTGRES_DB=' + DATABASE, PROBE_IMAGE]);
  try {
    await waitForProbe(name);
    docker(['cp', file, `${name}:${remote}`]);
    docker(['exec', name, 'pg_restore', '-U', 'postgres', '-d', DATABASE, '--no-owner', '--no-privileges', '--exit-on-error', '--single-transaction', remote]);
    const counts = parseCounts(docker(['exec', '-i', name, 'psql', '-U', 'postgres', '-d', DATABASE, '-At', '-v', 'ON_ERROR_STOP=1'], COUNT_SQL));
    assertNoAccountData(counts.tables);
    const excluded = EXCLUDED_DATA_TABLES.every(table => (counts.tables[table] ?? 0) === 0);
    const manifest = validateManifest({
      format: 1, createdAt: new Date().toISOString(), flywayVersion: counts.flyway, postgresMajor: counts.postgresMajor,
      file: CATALOGS[catalog].file, bytes: stat.size, sha256: await sha256File(file), url, tables: counts.tables,
      ...(excluded ? { excludedDataTables: EXCLUDED_DATA_TABLES } : {})
    }, catalog);
    assertCompatible(manifest, latestMigration(await fs.readdir(migrationDirectory)));
    await fs.writeFile(CATALOGS[catalog].manifest, JSON.stringify(manifest, null, 2) + '\n');
    console.log(`GAME_CATALOG_MANIFEST_RESULT ${JSON.stringify({ catalog, games: manifest.tables.games, bytes: manifest.bytes, sha256: manifest.sha256, flyway: manifest.flywayVersion })}`);
    if (path.basename(file) !== manifest.file) console.log(`GAME_CATALOG_MANIFEST_NOTE Release'e "${manifest.file}" adıyla yükleyin (indirme bu adla yazar)`);
  } finally {
    spawnSync('docker', ['rm', '-f', name], { stdio: 'ignore' });
  }
}

/** Geçici Postgres bağlantı kabul edene kadar bekler (en çok 60 sn). */
async function waitForProbe(name) {
  const deadline = Date.now() + 60_000;
  while (Date.now() < deadline) {
    if (spawnSync('docker', ['exec', name, 'pg_isready', '-U', 'postgres', '-d', DATABASE], { stdio: 'ignore' }).status === 0) return;
    await new Promise(done => setTimeout(done, 1000));
  }
  throw new Error('Geçici Postgres 60 sn içinde hazır olmadı');
}

export async function run(argv = process.argv.slice(2)) {
  const parsed = parseArguments(argv);
  const { mode, directory, replace, catalog } = parsed;
  if (mode === 'manifest') return writeManifest(parsed.file, catalog, parsed.url);
  if (mode === 'export') {
    if (catalog !== 'full') throw new Error('export yalnız tam katalog için (game_db\'nin tamamı); test dump için manifest kipini kullanın');
    return exportCatalog(directory);
  }
  const manifest = await readManifest(catalog);
  if (mode === 'download') return download(directory, manifest);
  if (mode === 'verify') {
    await verifyDumpFile(path.join(directory, manifest.file), manifest);
    assertCompatible(manifest, latestMigration(await fs.readdir(migrationDirectory)));
    console.log(`GAME_CATALOG_VERIFY_RESULT ${JSON.stringify({ games: manifest.tables.games, flyway: manifest.flywayVersion })}`);
    return;
  }
  return importCatalog(directory, replace, manifest);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try { await run(); }
  catch (error) { console.error(error.message); process.exitCode = 1; }
}
