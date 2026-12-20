import { describe, test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import {
  ACCOUNT_DATA_TABLES,
  CATALOGS,
  PROBE_IMAGE,
  assertCompatible,
  assertComposeContainer,
  assertDownloadUrl,
  assertNoAccountData,
  compareCounts,
  download,
  DUMP_FILE,
  importSummary,
  latestMigration,
  parseArguments,
  parseCounts,
  readManifest,
  sha256File,
  USAGE,
  validateManifest,
  DEFAULT_DIRECTORY,
  dumpedCounts,
  EXCLUDED_DATA_TABLES,
  excludeDataFlags,
  verifyDumpFile
} from "./game-catalog-import.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const script = join(here, "game-catalog-import.mjs");
const source = readFileSync(script, "utf8");
const validManifest = () => ({
  format: 1, createdAt: "2026-11-08T00:00:00Z", flywayVersion: 175, postgresMajor: 17, file: DUMP_FILE,
  bytes: 3, sha256: "a".repeat(64), url: null, tables: { games: 5, game_terms: 7 }
});

describe("game-catalog-import", () => {
  test("argümanlar: kip zorunlu, klasör verilmezse game-catalog-dump, --replace yalnız import ile", () => {
    assert.deepEqual(parseArguments(["import", "veri"]), { mode: "import", directory: resolve("veri"), replace: false, catalog: "full" });
    assert.equal(parseArguments(["import", "veri", "--replace"]).replace, true);
    assert.deepEqual(parseArguments(["import"]), { mode: "import", directory: DEFAULT_DIRECTORY, replace: false, catalog: "full" });
    assert.deepEqual(parseArguments(["import", "--replace"]), { mode: "import", directory: DEFAULT_DIRECTORY, replace: true, catalog: "full" });
    assert.ok(DEFAULT_DIRECTORY.endsWith("game-catalog-dump"));
    for (const bad of [[], ["sil", "veri"], ["export", "veri", "--replace"], ["import", "veri", "--baska"], ["import", "veri", "--replace", "fazla"], ["import", "--baska"]]) {
      assert.throws(() => parseArguments(bad), { message: USAGE }, bad.join(" "));
    }
  });

  test("katalog seçimi: varsayılan full, --catalog=test her kipte geçerli, bilinmeyen katalog reddedilir", () => {
    assert.deepEqual(parseArguments(["import", "--catalog=test", "--replace"]), { mode: "import", directory: DEFAULT_DIRECTORY, replace: true, catalog: "test" });
    assert.equal(parseArguments(["download", "--catalog=test"]).catalog, "test");
    assert.equal(parseArguments(["verify", "veri", "--catalog=full"]).catalog, "full");
    for (const bad of [["import", "--catalog=demo"], ["import", "--catalog="], ["verify", "--catalog"]]) {
      assert.throws(() => parseArguments(bad), { message: USAGE }, bad.join(" "));
    }
    assert.equal(CATALOGS.full.file, DUMP_FILE);
    assert.equal(CATALOGS.test.file, "ltz-game-catalog-100.dump");
    assert.notEqual(CATALOGS.full.manifest, CATALOGS.test.manifest);
  });

  test("manifest kipi: dump dosyası ve katalog zorunlu, adres yalnız izinli GitHub sunucusu", () => {
    const url = "https://github.com/o/r/releases/download/v1/ltz-game-catalog-100.dump";
    assert.deepEqual(parseArguments(["manifest", "a.dump", "--catalog=test", "--url=" + url]),
      { mode: "manifest", file: resolve("a.dump"), catalog: "test", url });
    assert.equal(parseArguments(["manifest", "a.dump", "--catalog=full"]).url, null);
    for (const bad of [["manifest", "a.dump"], ["manifest", "--catalog=test"], ["manifest", "a.dump", "b.dump", "--catalog=test"], ["manifest", "a.dump", "--catalog=test", "--replace"]]) {
      assert.throws(() => parseArguments(bad), { message: USAGE }, bad.join(" "));
    }
    assert.throws(() => parseArguments(["manifest", "a.dump", "--catalog=test", "--url=https://evil.example/x"]), /İndirme adresi/);
  });

  test("manifest kipi geçici, port yayınlamayan bir Postgres konteyneri kullanır ve dev veritabanına dokunmaz", () => {
    const body = source.slice(source.indexOf("export async function writeManifest"), source.indexOf("async function waitForProbe"));
    assert.equal(PROBE_IMAGE, "postgres:17-alpine");
    assert.match(body, /'run', '-d', '--rm'/);
    assert.ok(!/'-p'|--publish/.test(body), "port yayınlanmamalı");
    assert.ok(!/POSTGRES_CONTAINER|assertPostgres|psql\(/.test(body), "dev Postgres konteyneri kullanılmamalı");
    assert.match(body, /finally \{\s*spawnSync\('docker', \['rm', '-f', name\]/, "konteyner her durumda silinir");
    assert.match(body, /assertNoAccountData\(counts\.tables\)/);
  });

  test("manifest dosya adını seçilen katalogla doğrular", () => {
    assert.doesNotThrow(() => validateManifest({ ...validManifest(), file: CATALOGS.test.file }, "test"));
    assert.throws(() => validateManifest(validManifest(), "test"), /Manifest geçersiz: file/);
    assert.throws(() => validateManifest({ ...validManifest(), file: CATALOGS.test.file }), /Manifest geçersiz: file/);
  });

  test("yalnız ltz-dev yığınındaki beklenen servis konteyneri kabul edilir", () => {
    assertComposeContainer({ "com.docker.compose.project": "ltz-dev", "com.docker.compose.service": "postgres" }, "postgres");
    for (const labels of [{}, { "com.docker.compose.project": "baska", "com.docker.compose.service": "postgres" },
      { "com.docker.compose.project": "ltz-dev", "com.docker.compose.service": "auth-service" }]) {
      assert.throws(() => assertComposeContainer(labels, "postgres"), /Yalnız ltz-dev postgres konteyneri/);
    }
  });

  test("manifest: geçerli biçim kabul edilir, bozuk alanlar reddedilir", () => {
    assert.doesNotThrow(() => validateManifest(validManifest()));
    assert.doesNotThrow(() => validateManifest({ ...validManifest(), url: "https://github.com/o/r/releases/download/v1/ltz-game-catalog.dump" }));
    const cases = [{ format: 2 }, { file: "baska.dump" }, { sha256: "xyz" }, { bytes: 0 }, { bytes: 1.5 }, { flywayVersion: 5 },
      { tables: {} }, { tables: { games: 0 } }, { url: "http://github.com/x" }, { url: "https://example.com/x" }];
    for (const change of cases) assert.throws(() => validateManifest({ ...validManifest(), ...change }), /Manifest geçersiz|İndirme adresi/, JSON.stringify(change));
  });

  test("fiyat tablolarının verisi dump'a girmez: pg_dump bayrakları, manifest sayıları 0 ve doğrulama", () => {
    assert.deepEqual(EXCLUDED_DATA_TABLES, ["game_price_quotes", "game_price_refresh_state"]);
    assert.equal(excludeDataFlags(), "--exclude-table-data=game_price_quotes --exclude-table-data=game_price_refresh_state");
    assert.match(source, /pg_dump[^\n]*\$\{excludeDataFlags\(\)\}/, "dışa aktarma dışlama bayraklarını kullanır");
    assert.deepEqual(dumpedCounts({ games: 5, game_price_quotes: 900, game_price_refresh_state: 800, game_terms: 7 }),
      { games: 5, game_price_quotes: 0, game_price_refresh_state: 0, game_terms: 7 });
    const manifest = { ...validManifest(), tables: dumpedCounts({ games: 5, game_price_quotes: 900, game_price_refresh_state: 800 }), excludedDataTables: EXCLUDED_DATA_TABLES };
    assert.doesNotThrow(() => validateManifest(manifest));
    assert.throws(() => validateManifest({ ...manifest, excludedDataTables: ["games"] }), /excludedDataTables/, "yalnız izinli tablolar dışlanabilir");
    assert.throws(() => validateManifest({ ...manifest, excludedDataTables: "game_price_quotes" }), /excludedDataTables/);
    assert.throws(() => validateManifest({ ...manifest, tables: { games: 5, game_price_quotes: 900, game_price_refresh_state: 0 } }), /sayıları 0/, "dışlanan tablonun dump sayısı 0 olmalı");
    assert.doesNotThrow(() => validateManifest(validManifest()), "eski biçim (alan yok) geçerli kalır");
  });
  test("indirme adresi yalnız izinli GitHub sunucularına https ile gidebilir", () => {
    assertDownloadUrl("https://objects.githubusercontent.com/a/b");
    for (const bad of ["http://github.com/a", "https://evil.example/a", "https://github.com.evil.example/a", "dosya:///c:/x", "değil"]) {
      assert.throws(() => assertDownloadUrl(bad), /İndirme adresi/, bad);
    }
  });

  test("depodaki en yeni migration sürümü dosya adlarından bulunur; daha yeni dump reddedilir", () => {
    assert.equal(latestMigration(["V31__a.sql", "V175__b.sql", "V40__c.sql", "README.md"]), 175);
    assert.equal(latestMigration([]), 0);
    assert.doesNotThrow(() => assertCompatible({ flywayVersion: 175 }, 175));
    assert.doesNotThrow(() => assertCompatible({ flywayVersion: 174 }, 175));
    assert.throws(() => assertCompatible({ flywayVersion: 176 }, 175), /V176.*V175/);
  });

  test("hesap verisi içerebilecek tablo doluysa dışa aktarma reddedilir", () => {
    assert.doesNotThrow(() => assertNoAccountData({ games: 10, game_developer_feedback: 0 }));
    assert.throws(() => assertNoAccountData({ games: 10, game_developer_grants: 2 }), /game_developer_grants/);
    assert.ok(ACCOUNT_DATA_TABLES.includes("game_admin_audits") && ACCOUNT_DATA_TABLES.includes("game_developer_feedback"));
  });

  test("satır sayıları ayrıştırılır ve karşılaştırılır", () => {
    const counts = parseCounts(["games=5", "game_terms=7", "flyway=175", "pg=17", "gürültü", "x=y"].join("\n"));
    assert.deepEqual(counts, { tables: { games: 5, game_terms: 7 }, flyway: 175, postgresMajor: 17 });
    assert.deepEqual(compareCounts({ games: 5, game_terms: 7 }, { games: 5, game_terms: 7 }), []);
    assert.deepEqual(compareCounts({ games: 5, game_terms: 7 }, { games: 5, game_terms: 6 }), ["game_terms"]);
    assert.deepEqual(compareCounts({ games: 5 }, {}), ["games"]);
  });

  test("özet süzgeci yalnız bilinen satırları geçirir", () => {
    const out = ["POSTGRES_PASSWORD=gizli", "GAME_CATALOG_IMPORT_RESULT {}", "gürültü", "pg_restore: error: boom"].join("\n");
    assert.equal(importSummary(out), ["GAME_CATALOG_IMPORT_RESULT {}", "pg_restore: error: boom"].join("\n"));
  });

  test("dump doğrulaması: boyut ve SHA-256 eşleşmezse reddedilir; indirme adresiz manifest anlamlı hata verir", async () => {
    const dir = mkdtempSync(join(tmpdir(), "ltz-game-import-"));
    try {
      const file = join(dir, DUMP_FILE);
      writeFileSync(file, "abc");
      const manifest = { ...validManifest(), bytes: 3, sha256: await sha256File(file) };
      await verifyDumpFile(file, manifest);
      await assert.rejects(() => verifyDumpFile(file, { ...manifest, sha256: "0".repeat(64) }), /Dump bütünlüğü doğrulanamadı/);
      await assert.rejects(() => verifyDumpFile(file, { ...manifest, bytes: 4 }), /Dump bütünlüğü doğrulanamadı/);
      await assert.rejects(() => verifyDumpFile(join(dir, "yok.dump"), manifest), /Dump dosyası bulunamadı/);
      await assert.rejects(() => download(dir, manifest), /indirme adresi yok/);
    } finally {
      rmSync(dir, { recursive: true, force: true });
    }
  });

  test("indirme: yönlendirmeyi izler, izinli olmayan adrese gitmez, bozuk içeriği siler", async () => {
    const dir = mkdtempSync(join(tmpdir(), "ltz-game-download-"));
    try {
      const body = Buffer.from("abc");
      const manifest = { ...validManifest(), url: "https://github.com/o/r/releases/download/v1/x.dump", bytes: 3, sha256: await (async () => {
        const file = join(dir, "ornek"); writeFileSync(file, body); return sha256File(file);
      })() };
      const calls = [];
      const fetchOk = async (url) => {
        calls.push(url);
        if (url.startsWith("https://github.com/")) return { status: 302, ok: false, headers: new Headers({ location: "https://objects.githubusercontent.com/blob" }) };
        return { status: 200, ok: true, headers: new Headers(), body: new Response(body).body };
      };
      await download(dir, manifest, fetchOk);
      assert.equal(readFileSync(join(dir, DUMP_FILE), "utf8"), "abc");
      assert.equal(calls.length, 2);
      const evil = async () => ({ status: 302, ok: false, headers: new Headers({ location: "https://evil.example/x" }) });
      await assert.rejects(() => download(dir, manifest, evil), /İndirme adresi/);
      const wrong = async () => ({ status: 200, ok: true, headers: new Headers(), body: new Response("xyz").body });
      await assert.rejects(() => download(dir, manifest, wrong), /Dump bütünlüğü doğrulanamadı/);
    } finally {
      rmSync(dir, { recursive: true, force: true });
    }
  });

  test("depodaki manifest geçerlidir", async () => {
    const manifest = await readManifest();
    assert.ok(manifest.tables.games > 0 && manifest.flywayVersion >= 175);
  });

  test("depodaki test kataloğu manifesti geçerlidir ve GitHub Release adresini gösterir", async () => {
    const manifest = await readManifest("test");
    assert.equal(manifest.file, "ltz-game-catalog-100.dump");
    assert.equal(manifest.tables.games, 100);
    assert.match(manifest.url, /^https:\/\/github\.com\/alperrte\/lobbytwozero\/releases\/download\/[^/]+\/ltz-game-catalog-100\.dump$/);
    assert.ok(ACCOUNT_DATA_TABLES.every(name => (manifest.tables[name] ?? 0) === 0), "test dump hesap verisi içermez");
  });

  test("CLI: geçersiz kullanımda 1 koduyla çıkar, Docker'a hiç dokunmaz", () => {
    const result = spawnSync(process.execPath, [script, "sil", "veri"], { encoding: "utf8" });
    assert.equal(result.status, 1);
    assert.match(result.stderr, /Kullanım: node ops\/game-catalog-import\.mjs/);
  });

  test("gerçek ENV dosyası okunmaz ve konteynerin Config.Env değerine bakılmaz", () => {
    assert.ok(!/readFile\([^)]*\.env/.test(source), "ENV dosyası okunmamalı");
    assert.ok(!/Config\.Env/.test(source.replace(/\/\/.*$/gm, "")), "Config.Env incelenmemeli");
    assert.match(source, /\.Config\.Labels/);
  });
});
