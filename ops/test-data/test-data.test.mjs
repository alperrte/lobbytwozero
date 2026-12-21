import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { MOCK_DOMAIN, KEEP_TABLES, TARGET_DBS, asciiSlug, assertTestdataContainer, buildDataset, insertSql, lit, maskEmail, normalizeDisplayName, rngFrom } from "./generate.mjs";
import { PACK_DBS, PACK_FILE, RELEASE_URL, parseArgs, secretTableViolations } from "./pack.mjs";
import { assertEntryName, packTar, readTar } from "./tar.mjs";

const reference = JSON.parse(readFileSync(new URL("./reference.fixture.json", import.meta.url), "utf8"));

test("rngFrom aynı tohumla aynı diziyi üretir", () => {
  const a = rngFrom(42);
  const b = rngFrom(42);
  assert.deepEqual([a.next(), a.int(1, 9), a.uuid()], [b.next(), b.int(1, 9), b.uuid()]);
  assert.match(rngFrom(7).uuid(), /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
});

test("lit SQL değerlerini güvenli yazar", () => {
  assert.equal(lit(null), "NULL");
  assert.equal(lit(true), "true");
  assert.equal(lit(12.5), "12.5");
  assert.equal(lit("O'Brien"), "'O''Brien'");
  assert.equal(lit(["a", "b'c"]), "ARRAY['a','b''c']::text[]");
  assert.equal(lit([]), "'{}'::text[]");
  assert.equal(lit({ json: { k: "v'" } }), `'{"k":"v''"}'::jsonb`);
  assert.equal(lit(new Date(Date.UTC(2026, 0, 2))), "'2026-01-02T00:00:00.000Z'");
  assert.throws(() => lit(Number.NaN));
  assert.throws(() => lit("a\u0000b"));
});

test("metin yardımcıları Türkçe karakterleri doğru işler", () => {
  assert.equal(normalizeDisplayName("IŞIK Işıl"), "işik işil");
  assert.equal(asciiSlug("Çağrı'nın Öğütleri: Şimdi!"), "cagri-nin-ogutleri-simdi");
  assert.equal(maskEmail("mert_kaya@example.com"), "m***@example.com");
});

test("insertSql büyük tabloyu 400 satırlık parçalara böler", () => {
  const rows = Array.from({ length: 801 }, (_, i) => ({ id: i, name: `n${i}` }));
  const sql = insertSql("t", ["id", "name"], rows);
  assert.equal(sql.match(/insert into t \(id,name\) values/g).length, 3);
  assert.equal(insertSql("t", ["id"], []), "");
});

test("veri kümesi deterministiktir ve gizli değer içermez", () => {
  const first = buildDataset(reference);
  const second = buildDataset(reference);
  assert.deepEqual(first.sql, second.sql);
  assert.deepEqual(first.stats, second.stats);
  assert.equal(first.stats.accounts, 157);
  assert.ok(first.stats.reviews > 100 && first.stats.messages > 100 && first.stats.posts > 100);
  assert.deepEqual(Object.keys(first.sql).sort(), [...TARGET_DBS].sort());
  const all = Object.values(first.sql).flat().join("\n");
  assert.doesNotMatch(all, /\{argon2\}|\$argon2id\$/, "parola özeti yazılmamalı");
  const emails = [...all.matchAll(/'([a-z0-9_.+-]+@[a-z0-9.-]+)'/g)].map((m) => m[1]);
  assert.ok(emails.length > 0);
  for (const email of emails) assert.ok(email.endsWith(`@${MOCK_DOMAIN}`), `gerçek alan adı olmamalı: ${email}`);
});

test("farklı tohum farklı veri üretir", () => {
  assert.notDeepEqual(buildDataset(reference, 1).sql.auth_db, buildDataset(reference, 2).sql.auth_db);
});

test("üretici ve paketleyici yalnız ltz-testdata konteynerini kabul eder", () => {
  assert.doesNotThrow(() => assertTestdataContainer("ltz-testdata-postgres-1"));
  for (const name of ["ltz-dev-postgres-1", "postgres", "ltz-testdata-postgres-1; rm -rf /"]) {
    assert.throws(() => assertTestdataContainer(name));
    assert.throws(() => parseArgs(["--container", name]));
  }
  assert.throws(() => parseArgs(["--bilinmeyen"]));
});

test("sıfırlama migration ve katalog tablolarını korur", () => {
  for (const table of ["flyway_schema_history", "roles", "hardware_products", "content_categories"]) assert.ok(KEEP_TABLES.has(table));
  assert.ok(!KEEP_TABLES.has("accounts"));
});

test("paket gizli değer taşıyabilecek dolu tabloyu reddeder", () => {
  assert.deepEqual(secretTableViolations({ accounts: 10, refresh_tokens: 0, totp_credentials: 0 }), []);
  assert.deepEqual(secretTableViolations({ refresh_tokens: 1, device_credentials: 2, posts: 5 }), ["refresh_tokens", "device_credentials"]);
  assert.ok(PACK_DBS.includes("game_db") && PACK_DBS.includes("auth_db"));
  assert.equal(RELEASE_URL, `https://github.com/alperrte/lobbytwozero/releases/download/test-data-v1/${PACK_FILE}`);
});

test("tar yazıcı ve okuyucu gidiş-dönüş yapar", () => {
  const entries = [
    { name: "manifest.json", data: Buffer.from("{}\n") },
    { name: "auth_db.dump", data: Buffer.alloc(1300, 7) },
    { name: "empty.dump", data: Buffer.alloc(0) },
  ];
  const tar = packTar(entries, Date.UTC(2026, 11, 21));
  assert.equal(tar.length % 512, 0);
  const files = readTar(tar);
  assert.deepEqual([...files.keys()], entries.map((e) => e.name));
  for (const entry of entries) assert.ok(files.get(entry.name).equals(entry.data));
  assert.ok(packTar(entries, 0).equals(packTar(entries, 0)), "aynı girdi aynı çıktı");
});

test("tar okuyucu bozuk veya tehlikeli kaydı reddeder", () => {
  for (const name of ["../x", "a/b", "/etc/passwd", "Büyük", ""]) assert.throws(() => assertEntryName(name));
  const tar = packTar([{ name: "a.dump", data: Buffer.from("veri") }]);
  const corrupt = Buffer.from(tar);
  corrupt[0] = "b".charCodeAt(0);
  assert.throws(() => readTar(corrupt), /bozuk/);
  assert.throws(() => readTar(tar.subarray(0, 512)), /eksik/);
  const duplicate = Buffer.concat([tar.subarray(0, 1024), tar]);
  assert.throws(() => readTar(duplicate), /Yinelenen/);
});
