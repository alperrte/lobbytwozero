import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { CACHE_DIRECTORY, REPO_MANIFEST, devPassword, downloadPackage, incompatibleDatabases, parseInsertArgs, sampleLoginLines, serviceForDatabase, startOrder, validateRepoManifest, verifyPackage } from "../insert.mjs";
import { packTar } from "./test-data/tar.mjs";

const sha256 = (data) => createHash("sha256").update(data).digest("hex");
const GAME_ID = "0c4f6a3e-6a52-4f0e-9a43-1b2c3d4e5f60";

function samplePackage({ dbName = "auth_db", tamper = false } = {}) {
  const dump = Buffer.from("PGDMP örnek");
  const manifest = {
    format: 1, name: "ltz-test-data", version: 1, mockDomain: "example.com", accounts: 1, gameIds: [GAME_ID],
    databases: { [dbName]: { file: `${dbName}.dump`, bytes: dump.length, sha256: sha256(dump), flywayVersion: 70, tables: { accounts: 1 } } },
  };
  const tar = packTar([
    { name: "manifest.json", data: Buffer.from(JSON.stringify(manifest)) },
    { name: `${dbName}.dump`, data: tamper ? Buffer.from("PGDMP değişti") : dump },
  ]);
  const repo = { format: 1, version: 1, file: "ltz-test-data-v1.tar", bytes: tar.length, sha256: sha256(tar), url: "https://github.com/alperrte/lobbytwozero/releases/download/test-data-v1/ltz-test-data-v1.tar" };
  return { tar, repo };
}

test("argümanlar: varsayılanlar, bayraklar ve proje koruması", () => {
  assert.deepEqual(parseInsertArgs([]), { file: null, replace: false, yes: false, dryRun: false, project: "ltz-dev", help: false });
  const parsed = parseInsertArgs(["--file", "x.tar", "--replace", "--yes", "--dry-run", "--project", "ltz-testdata"]);
  assert.equal(parsed.file, path.resolve("x.tar"));
  assert.ok(parsed.replace && parsed.yes && parsed.dryRun);
  assert.equal(parsed.project, "ltz-testdata");
  assert.throws(() => parseInsertArgs(["--project", "ltz-prod"]), /--project/);
  assert.throws(() => parseInsertArgs(["--force"]), /Bilinmeyen/);
  assert.equal(parseInsertArgs(["-h"]).help, true);
});

test("depodaki manifest geçerli ve GitHub Releases adresini gösteriyor", () => {
  const manifest = validateRepoManifest(JSON.parse(fs.readFileSync(REPO_MANIFEST, "utf8")));
  assert.match(manifest.url, /^https:\/\/github\.com\/alperrte\/lobbytwozero\/releases\/download\/test-data-v\d+\//);
  assert.equal(path.basename(CACHE_DIRECTORY), "test-data");
});

test("manifest izinli olmayan adresi ve bozuk alanı reddeder", () => {
  const { repo } = samplePackage();
  assert.throws(() => validateRepoManifest({ ...repo, url: "http://github.com/a" }), /izinli/);
  assert.throws(() => validateRepoManifest({ ...repo, url: "https://example.com/a.tar" }), /izinli/);
  assert.throws(() => validateRepoManifest({ ...repo, sha256: "abc" }), /geçersiz/);
  assert.throws(() => validateRepoManifest({ ...repo, file: "../x.tar" }), /geçersiz/);
});

test("paket doğrulaması: doğru paket geçer, değişmiş paket reddedilir", () => {
  const { tar, repo } = samplePackage();
  const { manifest, files } = verifyPackage(tar, repo);
  assert.equal(manifest.accounts, 1);
  assert.ok(files.has("auth_db.dump"));
  assert.throws(() => verifyPackage(Buffer.concat([tar, Buffer.alloc(1)]), repo), /SHA-256/);
  const tampered = samplePackage({ tamper: true });
  assert.throws(() => verifyPackage(tampered.tar, tampered.repo), /bozuk/);
  const unknown = samplePackage({ dbName: "secret_db" });
  assert.throws(() => verifyPackage(unknown.tar, unknown.repo), /beklenmeyen/);
});

test("döküm depodan yeni şemadaysa reddedilir, eski veya eşitse kabul edilir", () => {
  const manifest = { databases: { auth_db: { flywayVersion: 70 }, user_db: { flywayVersion: 78 } } };
  assert.deepEqual(incompatibleDatabases(manifest, { auth_db: 70, user_db: 80 }), []);
  assert.deepEqual(incompatibleDatabases(manifest, { auth_db: 69, user_db: 78 }), ["auth_db (döküm V70, depo V69)"]);
  assert.equal(serviceForDatabase("auth_db"), "auth-service");
});

test("servisler önce Auth/User, en son gateway sırasıyla açılır", () => {
  const order = startOrder(["ltz-dev-api-gateway-1", "ltz-dev-review-service-1", "ltz-dev-user-service-1", "ltz-dev-auth-service-1", "ltz-dev-game-service-1"]);
  assert.deepEqual(order, ["ltz-dev-auth-service-1", "ltz-dev-user-service-1", "ltz-dev-game-service-1", "ltz-dev-review-service-1", "ltz-dev-api-gateway-1"]);
});

test("örnek giriş satırları yalnız geçerli adresleri rol sırasıyla yazar", () => {
  assert.deepEqual(sampleLoginLines({ ADMIN: "a@example.com", PLAYER: "p@example.com", MODERATOR: "kötü değer'; drop" }), [
    "PLAYER           p@example.com",
    "ADMIN            a@example.com",
  ]);
  assert.deepEqual(sampleLoginLines(undefined), []);
});

test("parola ortamdan alınır; yoksa açık hata verir", () => {
  const missing = path.join(os.tmpdir(), "ltz-yok.env");
  assert.equal(devPassword({ DEV_ACCOUNTS_PASSWORD: "test-only-value" }, missing).password, "test-only-value");
  assert.equal(devPassword({ DEV_ACCOUNTS_PASSWORD: "test-only-value" }, missing).domain, "ltz.com");
  assert.throws(() => devPassword({}, missing), /DEV_ACCOUNTS_PASSWORD/);
});

test("parola dosyadan okunurken yalnız DEV_ACCOUNTS_* satırları kullanılır", () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ltz-insert-test-"));
  try {
    const file = path.join(dir, ".env.dev");
    fs.writeFileSync(file, "JWT_SECRET=ignored\nDEV_ACCOUNTS_PASSWORD=file-only-value\nDEV_ACCOUNTS_DOMAIN=lab.test\n");
    assert.deepEqual(devPassword({}, file), { password: "file-only-value", domain: "lab.test" });
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

function fakeFetch(routes) {
  const calls = [];
  const impl = async (url) => {
    calls.push(url);
    const route = routes[url];
    if (!route) return new Response(null, { status: 404 });
    if (route.redirect) return new Response(null, { status: 302, headers: { location: route.redirect } });
    return new Response(route.body, { status: 200 });
  };
  return { impl, calls };
}

test("indirme izinli yönlendirmeyi izler ve dosyayı yazar", async () => {
  const { tar, repo } = samplePackage();
  const asset = "https://release-assets.githubusercontent.com/github-production-release-asset/1/x";
  const { impl, calls } = fakeFetch({ [repo.url]: { redirect: asset }, [asset]: { body: tar } });
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ltz-insert-dl-"));
  try {
    const file = await downloadPackage(repo, dir, impl);
    assert.deepEqual(calls, [repo.url, asset]);
    assert.ok(fs.readFileSync(file).equals(tar));
    assert.ok(!fs.existsSync(`${file}.part`));
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test("indirme izinsiz sunucuya yönlendirmeyi ve büyük dosyayı reddeder", async () => {
  const { tar, repo } = samplePackage();
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ltz-insert-dl-"));
  try {
    const evil = fakeFetch({ [repo.url]: { redirect: "https://evil.example.com/x.tar" } });
    await assert.rejects(downloadPackage(repo, dir, evil.impl), /izinli/);
    const big = fakeFetch({ [repo.url]: { body: Buffer.concat([tar, Buffer.alloc(10)]) } });
    await assert.rejects(downloadPackage(repo, dir, big.impl), /büyük/);
    assert.ok(!fs.existsSync(path.join(dir, `${repo.file}.part`)));
    const missing = fakeFetch({});
    await assert.rejects(downloadPackage(repo, dir, missing.impl), /HTTP 404/);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});
