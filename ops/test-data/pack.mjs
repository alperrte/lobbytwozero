#!/usr/bin/env node
/**
 * Test verisi paketi üretir: ayrık `ltz-testdata` Postgres'indeki veritabanlarını `pg_dump -Fc` ile döker, tek bir
 * tar dosyasında (`manifest.json` + `<db>.dump`) toplar ve depodaki `ops/test-data.manifest.json` dosyasını yazar.
 *
 * Kullanım: node ops/test-data/pack.mjs [--container ltz-testdata-postgres-1] [--out test-data/ltz-test-data-v1.tar]
 *
 * Yalnız ltz-testdata konteynerinden okur. Paketlemeden önce gizli değer taşıyabilecek tabloların (token, oturum, TOTP,
 * kimlik bilgisi) boş olduğunu ve hesap parola özetlerinin NULL olduğunu denetler; değilse durur.
 */
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { ANCHOR, MOCK_DOMAIN, TARGET_DBS, assertTestdataContainer } from "./generate.mjs";
import { packTar } from "./tar.mjs";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
export const PACK_VERSION = 1;
export const PACK_FILE = `ltz-test-data-v${PACK_VERSION}.tar`;
export const RELEASE_TAG = `test-data-v${PACK_VERSION}`;
export const RELEASE_URL = `https://github.com/alperrte/lobbytwozero/releases/download/${RELEASE_TAG}/${PACK_FILE}`;
export const PACK_DBS = [...TARGET_DBS, "game_db"];
export const REPO_MANIFEST = path.join(root, "ops/test-data.manifest.json");
/** Bu adı taşıyan tablolar pakette boş olmalı: gizli değer veya oturum taşıyabilirler. */
export const SECRET_TABLE_PATTERN = /(token|secret|totp|credential|session|otp_)/;

export const COUNT_SQL = `select coalesce(json_object_agg(tablename, (xpath('/row/c/text()',
  query_to_xml(format('select count(*) as c from public.%I', tablename), false, true, '')))[1]::text::bigint order by tablename), '{}')
  from pg_tables where schemaname = 'public';`;
/** Rol başına bir örnek giriş adresi (PLAYER için yalnız oyuncu rolü olan hesap). */
export const SAMPLE_LOGINS_SQL = `select coalesce(json_object_agg(code, email order by code), '{}') from (
  select r.code, min(a.email) as email from accounts a join account_roles ar on ar.account_id = a.id join roles r on r.id = ar.role_id
   where a.status = 'ACTIVE' and (r.code <> 'PLAYER' or not exists (
     select 1 from account_roles x join roles y on y.id = x.role_id where x.account_id = a.id and y.code <> 'PLAYER'))
   group by r.code) t;`;
export const FLYWAY_SQL = "select version from flyway_schema_history where success and version is not null order by installed_rank desc limit 1;";

const sha256 = (data) => createHash("sha256").update(data).digest("hex");

function docker(args, input) {
  const result = spawnSync("docker", args, { input, encoding: "utf8", maxBuffer: 64 * 1024 * 1024 });
  if (result.status !== 0) throw new Error(`docker ${args[0]}: ${(result.stderr || result.stdout || "").trim().slice(0, 1000)}`);
  return result.stdout;
}

const query = (container, db, sql) => docker(["exec", "-i", container, "sh", "-c", `psql -X -q -At -U "$POSTGRES_USER" -d ${db} -v ON_ERROR_STOP=1`], sql).trim();

/** Gizli değer taşıyabilecek dolu tabloları döndürür (boş liste = güvenli). */
export function secretTableViolations(tables) {
  return Object.entries(tables).filter(([name, count]) => SECRET_TABLE_PATTERN.test(name) && count > 0).map(([name]) => name);
}

export function parseArgs(argv) {
  const options = { container: "ltz-testdata-postgres-1", out: path.join(root, "test-data", PACK_FILE) };
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === "--container" && argv[i + 1]) options.container = argv[++i];
    else if (argv[i] === "--out" && argv[i + 1]) options.out = path.resolve(argv[++i]);
    else throw new Error("Kullanım: node ops/test-data/pack.mjs [--container ltz-testdata-postgres-1] [--out <dosya.tar>]");
  }
  assertTestdataContainer(options.container);
  return options;
}

async function main(argv) {
  const { container, out } = parseArgs(argv);
  const work = await fs.mkdtemp(path.join(os.tmpdir(), "ltz-pack-"));
  const entries = [];
  const databases = {};
  try {
    const plain = Number(query(container, "auth_db", "select count(*) from accounts where password_hash is not null;"));
    if (plain !== 0) throw new Error(`auth_db: ${plain} hesapta parola özeti var; paket parola taşımaz`);
    for (const db of PACK_DBS) {
      const tables = JSON.parse(query(container, db, COUNT_SQL));
      const leaked = secretTableViolations(tables);
      if (leaked.length) throw new Error(`${db}: gizli değer taşıyabilecek tablolar dolu: ${leaked.join(", ")}`);
      const remote = `/tmp/ltz-pack-${db}.dump`;
      docker(["exec", container, "sh", "-c", `pg_dump -U "$POSTGRES_USER" -d ${db} -Fc --no-owner --no-privileges -f ${remote}`]);
      const local = path.join(work, `${db}.dump`);
      docker(["cp", `${container}:${remote}`, local]);
      docker(["exec", container, "rm", "-f", remote]);
      const data = await fs.readFile(local);
      entries.push({ name: `${db}.dump`, data });
      databases[db] = { file: `${db}.dump`, bytes: data.length, sha256: sha256(data), flywayVersion: Number(query(container, db, FLYWAY_SQL)), tables };
      console.log(`  ✓ ${db} (${(data.length / 1024 / 1024).toFixed(1)} MB)`);
    }
    const gameIds = query(container, "game_db", "select id from games order by id;").split(/\r?\n/).filter(Boolean);
    const accounts = Number(query(container, "auth_db", `select count(*) from accounts where email like '%@${MOCK_DOMAIN}';`));
    const sampleLogins = JSON.parse(query(container, "auth_db", SAMPLE_LOGINS_SQL));
    const manifest = {
      format: 1, name: "ltz-test-data", version: PACK_VERSION, createdAt: new Date().toISOString(),
      anchor: new Date(ANCHOR).toISOString(), postgresMajor: 17, mockDomain: MOCK_DOMAIN, accounts, sampleLogins, gameIds, databases,
    };
    const tar = packTar([{ name: "manifest.json", data: Buffer.from(JSON.stringify(manifest, null, 2) + "\n") }, ...entries], ANCHOR);
    await fs.mkdir(path.dirname(out), { recursive: true });
    await fs.writeFile(out, tar);
    const repoManifest = { format: 1, version: PACK_VERSION, file: PACK_FILE, bytes: tar.length, sha256: sha256(tar), url: RELEASE_URL, createdAt: manifest.createdAt };
    await fs.writeFile(REPO_MANIFEST, JSON.stringify(repoManifest, null, 2) + "\n");
    console.log(`Paket: ${out} (${(tar.length / 1024 / 1024).toFixed(1)} MB, ${accounts} hesap)\nManifest: ${path.relative(root, REPO_MANIFEST)}`);
  } finally {
    await fs.rm(work, { recursive: true, force: true });
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main(process.argv.slice(2)).catch((error) => {
    console.error(`HATA: ${error.message}`);
    process.exit(1);
  });
}
