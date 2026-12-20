import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import {
  DATABASE_BOOTSTRAP,
  SECRET_CATALOG,
  STEAM_SYNC_KEYS,
  availableSecretGroups,
  devArguments,
  disabledFeatures,
  finalSummaryLines,
  googleRedirectUris,
  parseStartArgs,
  planDatabaseBootstrap,
  randomDatabaseValue,
  planSecretChanges,
  secretStatus,
  stripTerminalEscapes,
  validateSecret
} from "./start.mjs";

const root = dirname(fileURLToPath(import.meta.url));
// Sahte değerler: gerçek anahtar değil, yalnız çıktıda görünmediklerini denetlemek için ayırt edici dizgiler.
const FAKE = "fakeSecretValue123";
const allFilled = () => Object.fromEntries(SECRET_CATALOG.flatMap((group) => group.keys).map((key) => [key, `${FAKE}-${key}`]));

test("katalog: istenen tüm elle girilen anahtarlar var, her birinin sonucu yazılı", () => {
  const keys = SECRET_CATALOG.flatMap((group) => group.keys);
  for (const key of ["SONAR_TOKEN", "STEAM_WEB_API_KEY", "IGDB_CLIENT_ID", "IGDB_CLIENT_SECRET", "ITAD_API_KEY", "GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET", "GIPHY_API_KEY", "OPENAI_MODERATION_API_KEY"]) {
    assert.ok(keys.includes(key), key);
  }
  for (const group of SECRET_CATALOG) assert.ok(group.disabled.length > 10 && group.source.length > 0, group.id);
  // Her anahtarın kullanıcıya gösterilen kısa adı var (ENV adı ekrana çıkmaz).
  for (const group of SECRET_CATALOG) for (const key of group.keys) assert.ok(group.fields[key]?.length > 0, key);
  // Performance iptal edildi: eski istemci anahtarı ne sorulur ne üretilir.
  assert.ok(!keys.includes("AUTH_PERFORMANCE_SERVICE_CLIENT_SECRET"));
});

test("katalogdaki her anahtar .env.example'da tanımlı", () => {
  const example = readFileSync(resolve(root, ".env.example"), "utf8");
  for (const key of [...SECRET_CATALOG.flatMap((group) => group.keys), ...STEAM_SYNC_KEYS, "OPENAI_MODERATION_ENABLED", ...DATABASE_BOOTSTRAP.map((entry) => entry.key)]) {
    assert.match(example, new RegExp(`^${key}=`, "m"), key);
  }
  for (const entry of DATABASE_BOOTSTRAP) assert.match(example, new RegExp(`^${entry.key}=${entry.placeholder}$`, "m"), entry.key);
});

test("parseStartArgs: bayraklar ve bilinmeyen argüman", () => {
  assert.deepEqual(parseStartArgs([]), { help: false, yes: false, fullCatalog: false, noBuild: false, force: false, dryRun: false });
  assert.deepEqual(parseStartArgs(["--yes", "--full-catalog", "--no-build", "--force", "--dry-run"]), { help: false, yes: true, fullCatalog: true, noBuild: true, force: true, dryRun: true });
  assert.equal(parseStartArgs(["-h"]).help, true);
  assert.throws(() => parseStartArgs(["--yess"]), /Bilinmeyen argüman: --yess/);
  assert.throws(() => parseStartArgs(["all"]), /Bilinmeyen argüman/);
});

test("devArguments: varsayılan test kataloğu, anahtar ve e-posta adımları atlanır", () => {
  assert.deepEqual(devArguments(parseStartArgs([])), ["--all", "--skip-keys", "--no-mail", "--test-catalog"]);
  assert.deepEqual(devArguments(parseStartArgs(["--full-catalog", "--no-build", "--force", "--dry-run"])), ["--all", "--skip-keys", "--no-mail", "--no-build", "--force", "--dry-run"]);
});

test("validateSecret: biçim denetimi, hata mesajında değer yok", () => {
  assert.equal(validateSecret(`  ${FAKE}  `), FAKE);
  for (const bad of ["", "a b", "a\nb", "a\"b", "a'b", "x".repeat(513)]) {
    try {
      validateSecret(bad);
      assert.fail("hata bekleniyordu");
    } catch (error) {
      if (bad.length > 0) assert.ok(!error.message.includes(bad), "hata mesajı değeri içermemeli");
    }
  }
});

test("planSecretChanges: geç, koru, doldur, boşalt", () => {
  const current = { STEAM_WEB_API_KEY: "", IGDB_CLIENT_ID: "old-id", IGDB_CLIENT_SECRET: "old-secret", OPENAI_MODERATION_API_KEY: "", OPENAI_MODERATION_ENABLED: "false", STEAM_CATALOG_ENABLED: "false", GAME_CATALOG_SYNC_ENABLED: "false", GAME_ACHIEVEMENTS_SYNC_ENABLED: "false" };
  // Hiç yanıt yok = her şey korunur; türetilen bayraklar zaten doğru olduğundan değişiklik yok.
  assert.deepEqual(planSecretChanges(current), {});
  assert.deepEqual(planSecretChanges(current, { STEAM_WEB_API_KEY: { action: "skip" } }), {});
  assert.deepEqual(planSecretChanges(current, { GIPHY_API_KEY: { action: "set", value: FAKE } }), { GIPHY_API_KEY: FAKE });
  assert.deepEqual(planSecretChanges(current, { IGDB_CLIENT_ID: { action: "clear" }, IGDB_CLIENT_SECRET: { action: "clear" } }), { IGDB_CLIENT_ID: "", IGDB_CLIENT_SECRET: "" });
  assert.throws(() => planSecretChanges(current, { GIPHY_API_KEY: { action: "set", value: "a b" } }), /Boşluk/);
  assert.throws(() => planSecretChanges(current, { GIPHY_API_KEY: { action: "zap" } }), /bilinmeyen işlem/);
});

test("planSecretChanges: OpenAI anahtarı moderasyon bayrağını belirler", () => {
  const steamOff = Object.fromEntries(STEAM_SYNC_KEYS.map((key) => [key, "false"]));
  assert.deepEqual(planSecretChanges({ ...steamOff, OPENAI_MODERATION_ENABLED: "false" }, { OPENAI_MODERATION_API_KEY: { action: "set", value: FAKE } }), { OPENAI_MODERATION_API_KEY: FAKE, OPENAI_MODERATION_ENABLED: "true" });
  assert.deepEqual(planSecretChanges({ ...steamOff, OPENAI_MODERATION_API_KEY: FAKE, OPENAI_MODERATION_ENABLED: "true" }, { OPENAI_MODERATION_API_KEY: { action: "clear" } }), { OPENAI_MODERATION_API_KEY: "", OPENAI_MODERATION_ENABLED: "false" });
  // Anahtar yokken açık kalmış bayrak kapatılır (servis anahtarsız moderasyon denemesin).
  assert.deepEqual(planSecretChanges({ ...steamOff, OPENAI_MODERATION_ENABLED: "true" }), { OPENAI_MODERATION_ENABLED: "false" });
});

test("planSecretChanges: Steam senkronu yalnız seçilirse açılır, anahtar yoksa kapanır", () => {
  const off = Object.fromEntries(STEAM_SYNC_KEYS.map((key) => [key, "false"]));
  const on = Object.fromEntries(STEAM_SYNC_KEYS.map((key) => [key, "true"]));
  const withKey = { STEAM_WEB_API_KEY: FAKE, OPENAI_MODERATION_ENABLED: "false", ...off };
  assert.deepEqual(planSecretChanges(withKey, {}, undefined), {});
  assert.deepEqual(planSecretChanges(withKey, {}, true), on);
  assert.deepEqual(planSecretChanges({ ...withKey, ...on }, {}, false), off);
  assert.deepEqual(planSecretChanges({ ...withKey, ...on }, {}, undefined), {});
  assert.deepEqual(planSecretChanges({ ...withKey, ...on }, { STEAM_WEB_API_KEY: { action: "clear" } }, true), { STEAM_WEB_API_KEY: "", ...off });
});

test("disabledFeatures: boş ve yarım çiftler", () => {
  assert.deepEqual(disabledFeatures(allFilled()), []);
  const values = { ...allFilled(), GOOGLE_CLIENT_SECRET: "", GIPHY_API_KEY: "  " };
  const result = disabledFeatures(values);
  assert.deepEqual(result.map((item) => [item.id, item.partial]), [["google", true], ["giphy", false]]);
  // Bu kurulumda olan gruplar sayılır (sürüm paketinde Sonar yok); tam katalogla sayı sabittir.
  assert.equal(disabledFeatures({}, SECRET_CATALOG).length, SECRET_CATALOG.length);
  assert.equal(disabledFeatures({}).length, availableSecretGroups().length);
});

test("planDatabaseBootstrap: volume yoksa üretilir, varsa korunur; değer döndürmez", () => {
  const values = { POSTGRES_PASSWORD: "CHANGE_ME_FOR_DEV", SONAR_DB_PASSWORD: "CHANGE_ME_FOR_SONAR" };
  assert.deepEqual(planDatabaseBootstrap(values, () => false), { generate: ["POSTGRES_PASSWORD", "SONAR_DB_PASSWORD"], kept: [] });
  assert.deepEqual(planDatabaseBootstrap(values, (name) => name === "ltz-sonar_sonar_postgres_data"), {
    generate: ["POSTGRES_PASSWORD"],
    kept: [{ key: "SONAR_DB_PASSWORD", volume: "ltz-sonar_sonar_postgres_data" }]
  });
  // Gerçek değer hiç değiştirilmez, volume sorulmaz bile.
  let asked = false;
  assert.deepEqual(planDatabaseBootstrap({ POSTGRES_PASSWORD: FAKE, SONAR_DB_PASSWORD: FAKE }, () => { asked = true; return false; }), { generate: [], kept: [] });
  assert.equal(asked, false);
  // Boş değer de yer tutucu sayılır.
  assert.deepEqual(planDatabaseBootstrap({ POSTGRES_PASSWORD: "", SONAR_DB_PASSWORD: FAKE }, () => false).generate, ["POSTGRES_PASSWORD"]);
  // Üretilen değer URL-güvenli, 32 karakter ve her seferinde farklı.
  const first = randomDatabaseValue();
  assert.match(first, /^[A-Za-z0-9_-]{32}$/);
  assert.notEqual(first, randomDatabaseValue());
});

test("googleRedirectUris: AUTH_PUBLIC_BASE_URL'den türetilir", () => {
  assert.deepEqual(googleRedirectUris({}), ["http://localhost:5080/api/v1/auth/oauth/google/callback", "http://localhost:5080/api/v1/auth/oauth/google/link/callback"]);
  assert.deepEqual(googleRedirectUris({ AUTH_PUBLIC_BASE_URL: "https://api.example.test/" }), ["https://api.example.test/api/v1/auth/oauth/google/callback", "https://api.example.test/api/v1/auth/oauth/google/link/callback"]);
});

test("çıktılar hiçbir anahtar değeri içermez", () => {
  const values = { ...allFilled(), GIPHY_API_KEY: "", DEV_ACCOUNTS_PASSWORD: `${FAKE}-password` };
  const text = [
    ...SECRET_CATALOG.map((group) => secretStatus(values, group)),
    ...finalSummaryLines(values),
    ...planDatabaseBootstrap({ POSTGRES_PASSWORD: "CHANGE_ME_FOR_DEV", SONAR_DB_PASSWORD: FAKE }, () => true).kept.map(({ key, volume }) => `${key} ${volume}`)
  ].join("\n");
  assert.ok(!text.includes(FAKE), "çıktıda değer var");
  assert.match(text, /STEAM_WEB_API_KEY: dolu/);
  assert.match(text, /GIPHY anahtarı: Mesajlarda GIF/);
});

test("finalSummaryLines: hepsi doluyken kapalı özellik listesi yok", () => {
  const full = finalSummaryLines(allFilled()).join("\n");
  assert.match(full, /Tüm dış servis anahtarları dolu/);
  assert.match(full, /http:\/\/localhost:5001/);
  assert.doesNotMatch(full, /çalışmayacaklar/);
  const partial = finalSummaryLines({ ...allFilled(), IGDB_CLIENT_SECRET: "" }).join("\n");
  assert.match(partial, /IGDB.*\(yalnız biri dolu\)/);
});

test("availableSecretGroups: sonarqube/ olmayan sürüm paketinde Sonar sorulmaz ve özette çıkmaz", () => {
  const ids = (groups) => groups.map((group) => group.id);
  assert.deepEqual(ids(availableSecretGroups(() => true)), ids(SECRET_CATALOG));
  const withoutSonar = availableSecretGroups((path) => path !== "sonarqube/sonar.mjs");
  assert.ok(!ids(withoutSonar).includes("sonar"));
  assert.equal(withoutSonar.length, SECRET_CATALOG.length - 1);
  const summary = finalSummaryLines({}, withoutSonar).join("\n");
  assert.doesNotMatch(summary, /SonarQube/);
  assert.match(summary, /GIPHY anahtarı/);
});

test("stripTerminalEscapes: yapıştırma işaretleri ve ok tuşları anahtara karışmaz", () => {
  assert.equal(stripTerminalEscapes("\u001b[200~abc-123_XYZ\u001b[201~"), "abc-123_XYZ");
  assert.equal(stripTerminalEscapes("ab\u001b[Dc\u001b[A\u001bOB"), "abc");
  assert.equal(stripTerminalEscapes("anahtar\r"), "anahtar\r", "Enter korunur");
  assert.equal(stripTerminalEscapes("\u0003"), "\u0003", "Ctrl+C korunur");
  assert.equal(stripTerminalEscapes("düz-metin"), "düz-metin");
});

test("--help ve hatalı argüman: süreç olarak", () => {
  const help = spawnSync(process.execPath, [resolve(root, "start.mjs"), "--help"], { cwd: root, encoding: "utf8" });
  assert.equal(help.status, 0);
  assert.match(help.stdout, /Kullanım: node start\.mjs/);
  const bad = spawnSync(process.execPath, [resolve(root, "start.mjs"), "--nope"], { cwd: root, encoding: "utf8" });
  assert.equal(bad.status, 1);
  assert.match(bad.stderr, /Bilinmeyen argüman: --nope/);
});

test("kaynak: ENV yazımı atomik ve 0600, dev.mjs alt süreç olarak çağrılır", () => {
  const source = readFileSync(resolve(root, "start.mjs"), "utf8");
  assert.match(source, /writeFileSync\(temp, text, \{ mode: 0o600 \}\)/);
  assert.match(source, /spawnSync\(process\.execPath, \[resolve\(root, "ops", "dev\.mjs"\), "keys"\]/);
  // dev.mjs komutları process.exit çağırır: aynı süreçte main() çağrılmamalı.
  assert.doesNotMatch(source, /import \{[^}]*\bmain\b[^}]*\} from "\.\/ops\/dev\.mjs"/);
  // Değerler ekrana basılmaz: console.log içinde changes[...] / values[...] yok.
  assert.doesNotMatch(source, /console\.log\([^)]*(changes|values)\[/);
});
