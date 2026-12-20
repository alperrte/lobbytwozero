#!/usr/bin/env node
/**
 * LTZ tek komutla geliştirme ortamı: `node start.mjs`
 *
 * Tüm yığını (17 backend servisi, API Gateway, Postgres, Mailpit ve frontend) dev profilinde Docker'da kaldırır:
 *   1. Ön koşullar (Node 24.7+, Docker).
 *   2. Otomatik ENV: `node ops/dev.mjs keys` (.env.dev yoksa .env.example'dan oluşturur, anahtarları üretir) ve
 *      yeni kurulumda yer tutucu veritabanı parolaları.
 *   3. Elle girilmesi gereken dış servis anahtarları: her biri doldurulabilir ya da geçilebilir; geçilirse neyin çalışmayacağı söylenir.
 *   4. E-posta: Mailpit (gerçek mail gitmez) ya da Gmail SMTP.
 *   5. `node ops/dev.mjs --all --skip-keys --no-mail --test-catalog` (derleme, kataloglar, servisler, test hesapları).
 *
 * Bayraklar:
 *   --yes           hiçbir şey sorma: dolu değerleri koru, boşları geç, e-posta ayarını değiştirme
 *   --full-catalog  100 oyunluk test dökümü yerine tam oyun kataloğu
 *   --no-build      imajları yeniden derleme
 *   --force         Docker belleği yetmese de dene
 *   --dry-run       dosyaya ve Docker'a dokunmadan yapılacakları göster
 *
 * Değerler hiçbir zaman ekrana yazılmaz; yalnız "dolu / boş / üretildi" görünür. ENV dosyaları 0600 izniyle atomik yazılır.
 */
import { randomBytes } from "node:crypto";
import { spawnSync } from "node:child_process";
import { existsSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import {
  DEFAULT_MAIL_USER,
  applyEnvChanges,
  assertNodeSupported,
  composeArgs,
  describeSmtp,
  memoryVerdict,
  normalizeAppPassword,
  parseEnvText,
  smtpOffSettings,
  smtpOnSettings,
  validateGmailAddress
} from "./ops/dev.mjs";

const root = dirname(fileURLToPath(import.meta.url));
const ENV_FILES = [".env.dev", ".env"];

// #region catalog
/**
 * Mevcut betiklerin üretemediği, dış sağlayıcıdan alınan anahtarlar. `keys` birden çoksa çift halinde sorulur ve
 * ancak hepsi doluysa özellik çalışır. `disabled`: boş bırakılırsa kullanıcıya söylenen sonuç.
 */
export const SECRET_CATALOG = Object.freeze([
  {
    id: "steam",
    label: "Steam API anahtarı",
    keys: ["STEAM_WEB_API_KEY"],
    fields: { STEAM_WEB_API_KEY: "Anahtar" },
    source: "https://steamcommunity.com/dev/apikey",
    disabled: "Yeni oyunlar ve başarımlar Steam'den çekilmez (oyunlar dökümden gelir, Steam ile giriş çalışır)."
  },
  {
    id: "igdb",
    label: "IGDB (Twitch) anahtarları",
    keys: ["IGDB_CLIENT_ID", "IGDB_CLIENT_SECRET"],
    fields: { IGDB_CLIENT_ID: "Client ID", IGDB_CLIENT_SECRET: "Client Secret" },
    source: "https://dev.twitch.tv/console",
    disabled: "Oyun detayları (açıklama, çıkış tarihi, firmalar, diller) IGDB'den tamamlanmaz."
  },
  {
    id: "itad",
    label: "IsThereAnyDeal (ITAD) anahtarı",
    keys: ["ITAD_API_KEY"],
    fields: { ITAD_API_KEY: "Anahtar" },
    source: "https://isthereanydeal.com",
    disabled: "Fiyatlar güncellenmez; dökümdeki fiyatlar en geç 48 saat sonra eskir."
  },
  {
    id: "google",
    label: "Google giriş anahtarları",
    keys: ["GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"],
    fields: { GOOGLE_CLIENT_ID: "Client ID", GOOGLE_CLIENT_SECRET: "Client Secret" },
    source: "https://console.cloud.google.com/apis/credentials",
    disabled: "Google ile giriş çalışmaz (e-posta ve Steam ile giriş çalışır)."
  },
  {
    id: "giphy",
    label: "GIPHY anahtarı",
    keys: ["GIPHY_API_KEY"],
    fields: { GIPHY_API_KEY: "Anahtar" },
    source: "https://developers.giphy.com/dashboard",
    disabled: "Mesajlarda GIF aranamaz ve gönderilemez."
  },
  {
    id: "openai",
    label: "OpenAI anahtarı",
    keys: ["OPENAI_MODERATION_API_KEY"],
    fields: { OPENAI_MODERATION_API_KEY: "Anahtar" },
    source: "https://platform.openai.com/api-keys",
    disabled: "Otomatik içerik moderasyonu kapalı kalır (elle moderasyon çalışır)."
  },
  {
    id: "sonar",
    label: "SonarQube belirteci",
    keys: ["SONAR_TOKEN"],
    fields: { SONAR_TOKEN: "Belirteç" },
    source: "SonarQube (http://localhost:5199) > My Account > Security",
    // Sürüm paketinde sonarqube/ yoktur (.gitattributes export-ignore): orada bu anahtar sorulmaz.
    requires: "sonarqube/sonar.mjs",
    disabled: "Yalnız kod kalitesi analizi (sonarqube/sonar.mjs) çalışmaz; uygulama etkilenmez."
  }
]);

/** Steam anahtarına bağlı zamanlanmış işler. Açılırsa tüm Steam kataloğu çekilir; bu yüzden varsayılan kapalıdır. */
export const STEAM_SYNC_KEYS = Object.freeze(["STEAM_CATALOG_ENABLED", "GAME_CATALOG_SYNC_ENABLED", "GAME_ACHIEVEMENTS_SYNC_ENABLED"]);

/**
 * Yeni kurulumda üretilebilecek veritabanı parolaları. Volume zaten varsa parola değiştirilmez: Postgres parolayı yalnız
 * ilk açılışta yazar, değiştirmek mevcut veritabanına bağlantıyı koparır.
 */
export const DATABASE_BOOTSTRAP = Object.freeze([
  { key: "POSTGRES_PASSWORD", placeholder: "CHANGE_ME_FOR_DEV", volume: "ltz-dev_postgres_data" },
  { key: "SONAR_DB_PASSWORD", placeholder: "CHANGE_ME_FOR_SONAR", volume: "ltz-sonar_sonar_postgres_data" }
]);

const SECRET_MAX_LENGTH = 512;
const START_FLAGS = new Set(["--yes", "--full-catalog", "--no-build", "--force", "--dry-run", "--help", "-h"]);
// #endregion catalog

// #region pure
/** Bayrakları doğrular. Bilinmeyen bayrak ya da konumsal argüman hata verir (yazım hatası sessizce yutulmasın). */
export function parseStartArgs(argv) {
  const unknown = argv.filter((arg) => !START_FLAGS.has(arg));
  if (unknown.length > 0) throw new Error(`Bilinmeyen argüman: ${unknown.join(" ")}. Yardım: node start.mjs --help`);
  const has = (flag) => argv.includes(flag);
  return {
    help: has("--help") || has("-h"),
    yes: has("--yes"),
    fullCatalog: has("--full-catalog"),
    noBuild: has("--no-build"),
    force: has("--force"),
    dryRun: has("--dry-run")
  };
}

/** `ops/dev.mjs`'e geçirilecek argümanlar: e-posta ve anahtar adımlarını bu betik yaptığı için atlanır. */
export function devArguments(options) {
  return [
    "--all",
    "--skip-keys",
    "--no-mail",
    ...(options.fullCatalog ? [] : ["--test-catalog"]),
    ...(options.noBuild ? ["--no-build"] : []),
    ...(options.force ? ["--force"] : []),
    ...(options.dryRun ? ["--dry-run"] : [])
  ];
}

/** Girilen anahtarın biçim denetimi. Hata mesajı değeri ASLA içermez. */
export function validateSecret(raw) {
  const value = String(raw ?? "").trim();
  if (value === "") throw new Error("Boş değer.");
  if (value.length > SECRET_MAX_LENGTH) throw new Error(`En çok ${SECRET_MAX_LENGTH} karakter olabilir.`);
  if (/[\s"'`]/.test(value)) throw new Error("Boşluk, satır sonu veya tırnak içeremez.");
  return value;
}

const filled = (values, key) => String(values[key] ?? "").trim() !== "";

/**
 * Sihirbaz kararlarından ENV değişikliklerini çıkarır (saf; dosya yok).
 *  - `answers[KEY]`: { action: "keep" | "skip" | "set" | "clear", value? }. Yanıt yoksa "keep".
 *  - `steamSync`: true/false = kullanıcı seçti, undefined = sorulmadı (mevcut ayar korunur).
 * Türetilenler: OpenAI anahtarı doluysa moderasyon açık, boşsa kapalı; Steam anahtarı boşsa Steam işleri kapalı.
 * Yalnız gerçekten değişen anahtarlar döner.
 */
export function planSecretChanges(current, answers = {}, steamSync = undefined) {
  const next = {};
  for (const group of SECRET_CATALOG) {
    for (const key of group.keys) {
      const answer = answers[key] ?? { action: "keep" };
      if (answer.action === "set") next[key] = validateSecret(answer.value);
      else if (answer.action === "clear") next[key] = "";
      else if (!["keep", "skip"].includes(answer.action)) throw new Error(`${key}: bilinmeyen işlem.`);
    }
  }
  const final = { ...current, ...next };
  next.OPENAI_MODERATION_ENABLED = filled(final, "OPENAI_MODERATION_API_KEY") ? "true" : "false";
  if (!filled(final, "STEAM_WEB_API_KEY")) {
    for (const key of STEAM_SYNC_KEYS) next[key] = "false";
  } else if (steamSync !== undefined) {
    for (const key of STEAM_SYNC_KEYS) next[key] = steamSync ? "true" : "false";
  }
  return Object.fromEntries(Object.entries(next).filter(([key, value]) => String(current[key] ?? "") !== value));
}

/** Bu kurulumda anlamı olan gruplar: `requires` dosyası yoksa (ör. sürüm paketinde Sonar) grup atlanır. */
export function availableSecretGroups(exists = (path) => existsSync(resolve(root, path))) {
  return SECRET_CATALOG.filter((group) => !group.requires || exists(group.requires));
}

/** Tamamı dolu olmayan gruplar: çalışmayacak özellikler. `partial`: çiftin yalnız biri dolu (yanlış yapılandırma). */
export function disabledFeatures(values, groups = availableSecretGroups()) {
  return groups.flatMap((group) => {
    const count = group.keys.filter((key) => filled(values, key)).length;
    if (count === group.keys.length) return [];
    return [{ id: group.id, label: group.label, disabled: group.disabled, partial: count > 0 }];
  });
}

/**
 * Yer tutucu (ya da boş) veritabanı parolaları için plan. `volumeExists(name)`: Docker volume var mı.
 * Değer üretmez ve döndürmez (çıktıya yalnız anahtar ve volume adı gider):
 *  - `generate`: volume'u olmadığı için yeni değer üretilecek anahtar adları;
 *  - `kept`: volume'u bu değerle kurulmuş olduğu için dokunulmayanlar ({ key, volume }).
 */
export function planDatabaseBootstrap(values, volumeExists) {
  const generate = [];
  const kept = [];
  for (const entry of DATABASE_BOOTSTRAP) {
    const value = String(values[entry.key] ?? "").trim();
    if (value !== "" && value !== entry.placeholder) continue;
    if (volumeExists(entry.volume)) kept.push({ key: entry.key, volume: entry.volume });
    else generate.push(entry.key);
  }
  return { generate, kept };
}

/** Yeni veritabanı parolası: 24 rastgele bayt, URL-güvenli 32 karakter. */
export function randomDatabaseValue() {
  return randomBytes(24).toString("base64url");
}

/** Google için kaydedilmesi gereken iki yönlendirme adresi (değer değil, adres). */
export function googleRedirectUris(values) {
  const base = String(values.AUTH_PUBLIC_BASE_URL ?? "").trim().replace(/\/+$/, "") || "http://localhost:5080";
  return [`${base}/api/v1/auth/oauth/google/callback`, `${base}/api/v1/auth/oauth/google/link/callback`];
}

/** Bir anahtar grubunun durumu: yalnız dolu/boş (değer gösterilmez). */
export function secretStatus(values, group) {
  return group.keys.map((key) => `${key}: ${filled(values, key) ? "dolu" : "boş"}`).join(", ");
}

/**
 * Kapanış özeti: `ops/dev.mjs` hesapları, parolanın yerini ve e-postayı zaten yazdı; burada adresler ve anahtarı girilmediği
 * için çalışmayacak özellikler kalır (değer içermez).
 */
export function finalSummaryLines(values, groups = availableSecretGroups()) {
  const disabled = disabledFeatures(values, groups);
  const lines = ["", "  Uygulama:  http://localhost:5001    Gateway: http://localhost:5080    Ayrıntı: ops/KULLANIM.md"];
  if (disabled.length === 0) return [...lines, "  Tüm dış servis anahtarları dolu."];
  lines.push("  Anahtarı girilmediği için çalışmayacaklar:");
  for (const item of disabled) lines.push(`   - ${item.label}${item.partial ? " (yalnız biri dolu)" : ""}: ${item.disabled}`);
  lines.push("  Sonradan eklemek için tekrar: node start.mjs (dolu olanlar korunur)");
  return lines;
}
// #endregion pure

// #region io
function writeAtomic(path, text) {
  const temp = `${path}.tmp`;
  writeFileSync(temp, text, { mode: 0o600 });
  renameSync(temp, path);
}

/** Var olan ENV dosyaları (.env.dev önce: Compose onu okur). */
function envTargets() {
  return ENV_FILES.map((name) => resolve(root, name)).filter((file) => existsSync(file));
}

/** Değerler .env.dev'den (yoksa .env, o da yoksa .env.example) okunur. */
function readValues() {
  const [primary] = envTargets();
  const source = primary ?? resolve(root, ".env.example");
  return existsSync(source) ? parseEnvText(readFileSync(source, "utf8")) : {};
}

/** Değişiklikleri tüm ENV dosyalarına aynı anda yazar (dosyalar senkron kalır). Değer yazdırılmaz. */
function applyToEnvFiles(changes, dryRun) {
  const keys = Object.keys(changes);
  if (keys.length === 0) return;
  if (dryRun) {
    console.log(`  (kuru çalıştırma) yazılacak: ${keys.join(", ")}`);
    return;
  }
  for (const file of envTargets()) writeAtomic(file, applyEnvChanges(readFileSync(file, "utf8"), changes));
  console.log(`  ✓ Yazıldı (${envTargets().map((file) => file.slice(root.length + 1)).join(", ")}): ${keys.join(", ")}`);
}

function dockerRunning() {
  return spawnSync("docker", ["info", "--format", "{{.ServerVersion}}"], { encoding: "utf8" }).status === 0;
}

function volumeExists(name) {
  return spawnSync("docker", ["volume", "inspect", name], { encoding: "utf8" }).status === 0;
}

function ask(question) {
  process.stdout.write(question);
  return new Promise((done) => {
    process.stdin.resume();
    process.stdin.once("data", (chunk) => {
      process.stdin.pause();
      done(String(chunk).trim());
    });
  });
}

/**
 * Terminal kaçış dizilerini siler: ok tuşları (ESC [ A, ESC O A) ve yapıştırma işaretleri (ESC [ 200~ / ESC [ 201~).
 * Yoksa gizli girdide "[A" ya da "[200~" gibi parçalar anahtara karışır.
 */
export function stripTerminalEscapes(chunk) {
  return String(chunk).replace(/\u001b(?:\[[0-9;?]*[ -/]*[@-~]|O.)?/gu, "");
}

/** Yazılanı göstermeden okur (her karakter * olarak görünür). Yapıştırma (Ctrl+V, sağ tık) çalışır. Ctrl+C iptal eder. */
function askHidden(question) {
  process.stdout.write(question);
  return new Promise((done, reject) => {
    const stdin = process.stdin;
    stdin.setRawMode(true);
    stdin.resume();
    stdin.setEncoding("utf8");
    let value = "";
    const finish = () => {
      stdin.setRawMode(false);
      stdin.pause();
      stdin.off("data", onData);
    };
    const onData = (chunk) => {
      for (const char of stripTerminalEscapes(chunk)) {
        if (char === "\u0003") {
          finish();
          reject(new Error("İptal edildi."));
          return;
        }
        if (char === "\r" || char === "\n") {
          finish();
          process.stdout.write("\n");
          done(value);
          return;
        }
        if (char === "\u007f" || char === "\b") {
          if (value.length > 0) process.stdout.write("\b \b");
          value = value.slice(0, -1);
        } else if (char >= " ") {
          value += char;
          process.stdout.write("*");
        }
      }
    };
    stdin.on("data", onData);
  });
}

async function askSecret(prompt) {
  for (let attempt = 0; attempt < 3; attempt += 1) {
    const raw = await askHidden(prompt);
    if (raw.trim() === "") return null;
    try {
      return validateSecret(raw);
    } catch (error) {
      console.log(`    ✗ ${error.message}`);
    }
  }
  console.log("    Üç hatalı deneme: bu anahtar değiştirilmedi.");
  return null;
}
// #endregion io

// #region steps
function step(number, total, title) {
  console.log(`\n[${number}/${total}] ${title}`);
}

function prerequisites(options) {
  assertNodeSupported();
  if (!options.dryRun && !dockerRunning()) throw new Error("Docker çalışmıyor. Docker Desktop'ı başlat ve tekrar dene.");
  console.log(`  ✓ Node ${process.versions.node}${options.dryRun ? "" : ", Docker çalışıyor"}`);
}

/** Bellek erken uyarısı: yetmiyorsa etkileşimli kullanıcıya sorulur ve "evet" `--force` olur. */
async function checkMemory(options, interactive) {
  if (options.dryRun || options.force) return;
  const envFile = existsSync(resolve(root, ".env.dev")) ? ".env.dev" : ".env.example";
  const config = spawnSync("docker", [...composeArgs(envFile), "config", "--services"], { cwd: root, encoding: "utf8" });
  const info = spawnSync("docker", ["info", "--format", "{{.MemTotal}}"], { encoding: "utf8" });
  const services = config.status === 0 ? config.stdout.split(/\r?\n/).map((line) => line.trim()).filter(Boolean) : [];
  const dockerMemBytes = Number.parseInt(String(info.stdout ?? "").trim(), 10);
  if (services.length === 0 || !Number.isFinite(dockerMemBytes)) return;
  const verdict = memoryVerdict({ services, dockerMemBytes });
  const need = (verdict.needMb / 1024).toFixed(1);
  const have = (verdict.haveMb / 1024).toFixed(1);
  if (verdict.ok) {
    console.log(`  ✓ Bellek: ${services.length} servis ~${need} GB ister, Docker'da ${have} GB var`);
    return;
  }
  console.log(`  ! Bellek: ${services.length} servis ~${need} GB ister, Docker'a ${have} GB ayrılmış.`);
  console.log("    Docker Desktop > Settings > Resources ile ya da ~/.wslconfig içine memory=10GB yazıp `wsl --shutdown` ile artırılabilir.");
  if (!interactive) return;
  const answer = (await ask("    Yine de devam edilsin mi? (e/H): ")).toLowerCase();
  if (answer !== "e" && answer !== "evet") throw new Error("Bellek yetersiz: iptal edildi.");
  options.force = true;
}

function runDevKeys(options) {
  if (options.dryRun) {
    console.log(`  (kuru çalıştırma) node ops/dev.mjs keys${envTargets().length === 0 ? "  (.env.dev, .env.example'dan oluşturulur)" : ""}`);
    return;
  }
  const result = spawnSync(process.execPath, [resolve(root, "ops", "dev.mjs"), "keys"], { cwd: root, stdio: "inherit" });
  if (result.status !== 0) throw new Error("node ops/dev.mjs keys başarısız oldu (yukarıdaki çıktıya bak).");
}

function fillPlaceholders(options) {
  const values = readValues();
  const exists = options.dryRun && !dockerRunning() ? () => true : volumeExists;
  const { generate, kept } = planDatabaseBootstrap(values, exists);
  for (const { key, volume } of kept) console.log(`  ! ${key} yer tutucu değerde, ama ${volume} volume'u bu değerle kurulmuş: değiştirilmedi.`);
  if (generate.length === 0) {
    if (kept.length === 0) console.log("  ✓ Veritabanı parolaları ayarlı");
    return;
  }
  console.log(`  Üretildi: ${generate.join(", ")} (yeni kurulum)`);
  applyToEnvFiles(Object.fromEntries(generate.map((key) => [key, randomDatabaseValue()])), options.dryRun);
}

async function secretWizard(options, interactive) {
  const values = readValues();
  const answers = {};
  const groups = availableSecretGroups();
  let steamSync;
  if (!interactive) {
    for (const group of groups) console.log(`  ${group.label}: ${secretStatus(values, group)}`);
    console.log("  (soru sorulmadı: dolu olanlar korunur, boşlar geçilir)");
  } else {
    console.log("  Hepsi isteğe bağlı. Anahtarı yapıştırıp Enter'a bas; yoksa sadece Enter'a bas.");
    for (const [index, group] of groups.entries()) {
      const allFilled = group.keys.every((key) => filled(values, key));
      console.log(`\n  ${index + 1}/${groups.length}  ${group.label}  ${allFilled ? "(kayıtlı ✓)" : "(boş)"}`);
      console.log(`       Yoksa: ${group.disabled}`);
      console.log(`       Nereden: ${group.source}`);
      for (const key of group.keys) {
        const hint = filled(values, key) ? "Enter = aynı kalsın" : "Enter = geç";
        const value = await askSecret(`       ${group.fields[key]} (${hint}): `);
        answers[key] = value === null ? { action: "keep" } : { action: "set", value };
      }
      const after = group.keys.filter((key) => answers[key].action === "set" || filled(values, key)).length;
      if (after > 0 && after < group.keys.length) console.log("       ! İkisi birlikte gerekli: yalnız biri dolu olduğu için çalışmaz.");
      if (group.id === "google" && group.keys.some((key) => answers[key].action === "set")) {
        console.log("       Google Console'da yetkili yönlendirme adreslerine şunları ekle:");
        for (const uri of googleRedirectUris(values)) console.log(`         ${uri}`);
      }
      if (group.id === "steam" && after === group.keys.length) {
        const enabled = STEAM_SYNC_KEYS.every((key) => String(values[key] ?? "").trim() === "true");
        const sync = (await ask(`       Steam'den oyun ve başarım senkronu açık olsun mu? Uzun sürer. (${enabled ? "E/h" : "e/H"}): `)).toLowerCase();
        if (["e", "evet"].includes(sync)) steamSync = true;
        else if (["h", "hayır", "hayir"].includes(sync)) steamSync = false;
      }
    }
  }
  const changes = planSecretChanges(values, answers, steamSync);
  if (Object.keys(changes).length === 0) console.log("\n  ✓ Anahtarlarda değişiklik yok");
  else applyToEnvFiles(changes, options.dryRun);
}

async function chooseMail(options, interactive) {
  const primary = envTargets()[0];
  const state = primary ? describeSmtp(readFileSync(primary, "utf8")) : { real: false, passwordSet: false };
  const configured = state.real && state.passwordSet;
  console.log(`  Şu an: ${configured ? "Gmail SMTP (gerçek mail gider)" : "Mailpit (gerçek mail gitmez)"}`);
  if (!interactive) {
    console.log("  (soru sorulmadı: mevcut ayar korunur)");
    return;
  }
  const menu = configured
    ? ["Şu anki Gmail hesabı kalsın", "Mailpit'e geç (gerçek mail gitmez)", "Başka bir Gmail hesabı gir"]
    : ["Mailpit: gerçek mail gitmez, mailleri http://localhost:8025 adresinde görürsün", "Gmail: mailler gerçek adreslere gider"];
  console.log("  Mailler nereye gitsin?");
  menu.forEach((text, index) => console.log(`    ${index + 1}) ${text}`));
  const choice = await ask("  Seçim (Enter = 1): ");
  const wantsGmail = configured ? choice === "3" : choice === "2";
  const wantsMailpit = configured ? choice === "2" : false;
  if (wantsMailpit) {
    applyToEnvFiles(smtpOffSettings(), options.dryRun);
    console.log("  ✓ Mailpit: http://localhost:8025");
    return;
  }
  if (!wantsGmail) {
    console.log(configured ? "  ✓ Gmail korunuyor" : "  ✓ Mailpit: http://localhost:8025");
    return;
  }
  let address;
  try {
    address = validateGmailAddress((await ask(`  Gmail adresi (Enter = ${DEFAULT_MAIL_USER}): `)) || DEFAULT_MAIL_USER);
  } catch (error) {
    console.log(`  ✗ ${error.message} E-posta ayarı değiştirilmedi.`);
    return;
  }
  console.log("  Uygulama şifresi: Google Hesabı > Güvenlik > 2 adımlı doğrulama > Uygulama şifreleri (16 harf).");
  for (let attempt = 0; attempt < 3; attempt += 1) {
    const raw = await askHidden("  Uygulama şifresi (Enter = vazgeç): ");
    if (raw.trim() === "") break;
    try {
      applyToEnvFiles(smtpOnSettings(address, normalizeAppPassword(raw)), options.dryRun);
      console.log("  ✓ Gmail SMTP açıldı. Kapatmak için: node ops/dev.mjs mail off");
      return;
    } catch (error) {
      console.log(`  ✗ ${error.message}`);
    }
  }
  console.log("  E-posta ayarı değiştirilmedi.");
}

function runStack(options) {
  const args = devArguments(options);
  console.log(`  node ops/dev.mjs ${args.join(" ")}`);
  const result = spawnSync(process.execPath, [resolve(root, "ops", "dev.mjs"), ...args], { cwd: root, stdio: "inherit" });
  return result.status ?? 1;
}
// #endregion steps

const HELP = `Kullanım: node start.mjs [--yes] [--full-catalog] [--no-build] [--force] [--dry-run]

Tüm LTZ'yi (backend servisleri, Postgres, Mailpit, frontend) dev profilinde Docker'da kaldırır.
  --yes           soru sorma: dolu anahtarları koru, boşları geç, e-posta ayarını değiştirme
  --full-catalog  100 oyunluk test dökümü yerine tam oyun kataloğu
  --no-build      imajları yeniden derleme
  --force         Docker belleği yetmese de dene
  --dry-run       dosyaya ve Docker'a dokunmadan yapılacakları göster`;

export async function main(argv = process.argv.slice(2)) {
  const options = parseStartArgs(argv);
  if (options.help) {
    console.log(HELP);
    return 0;
  }
  const interactive = !options.yes && !options.dryRun && Boolean(process.stdin.isTTY && process.stdout.isTTY);
  const TOTAL = 6;
  console.log(`LTZ başlatılıyor${options.dryRun ? " (kuru çalıştırma)" : ""}${interactive ? "" : " (soru sorulmadan)"}`);

  step(1, TOTAL, "Ön koşullar");
  prerequisites(options);
  await checkMemory(options, interactive);

  step(2, TOTAL, "Otomatik anahtarlar ve .env.dev");
  runDevKeys(options);
  fillPlaceholders(options);

  step(3, TOTAL, "Dış servis anahtarları");
  await secretWizard(options, interactive);

  step(4, TOTAL, "E-posta");
  await chooseMail(options, interactive);

  step(5, TOTAL, `Yığın (${options.fullCatalog ? "tam katalog" : "100 oyunluk test kataloğu"})`);
  const status = runStack(options);
  if (status !== 0) {
    console.error(`\n✗ ops/dev.mjs ${status} koduyla bitti (yukarıdaki çıktıya bak). Ayrıntı: ops/KULLANIM.md`);
    return status;
  }

  step(6, TOTAL, "Dış servis özeti");
  for (const line of finalSummaryLines(readValues())) console.log(line);
  return 0;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    process.exitCode = await main();
  } catch (error) {
    console.error(`✗ ${error.message}`);
    process.exitCode = 1;
  }
}
