import { execFileSync } from "node:child_process";
import { createHmac, randomBytes } from "node:crypto";
import { crc32, deflateSync } from "node:zlib";
import { expect, request, type APIRequestContext, type Page } from "@playwright/test";

export const WEB = "http://localhost:5001";
const GATEWAY = "http://localhost:5080";
const MAILPIT = "http://localhost:8025";

export type User = { email: string; username: string; password: string };

export function newUser(): User {
  const id = randomBytes(5).toString("hex");
  return { email: `qa_${id}@example.test`, username: `qa_${id}`, password: `Qa!${randomBytes(9).toString("base64url")}7x` };
}

const sleep = (ms: number) => new Promise((done) => setTimeout(done, ms));

// ---------- Mailpit ----------
type Mail = { ID: string; Subject: string };

export async function mails(to: string): Promise<Mail[]> {
  const response = await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${to}`)}&limit=100`);
  return ((await response.json()) as { messages: Mail[] }).messages;
}

/** Konusu eşleşen en yeni e-postanın düz metnini bekler. */
export async function waitMail(to: string, subject: RegExp): Promise<string> {
  for (let attempt = 0; attempt < 80; attempt++) {
    const found = (await mails(to)).find((mail) => subject.test(mail.Subject));
    if (found) {
      const body = await fetch(`${MAILPIT}/api/v1/message/${found.ID}`);
      return ((await body.json()) as { Text: string }).Text;
    }
    await sleep(500);
  }
  throw new Error(`E-posta gelmedi: ${subject}`);
}

export function codeIn(text: string): string {
  const match = text.match(/(?<!\d)\d{6}(?!\d)/);
  if (!match) throw new Error("E-postada 6 haneli kod yok");
  return match[0];
}

export function linkIn(text: string): string {
  const match = text.match(/https?:\/\/\S+#\S+/);
  if (!match) throw new Error("E-postada bağlantı yok");
  return match[0];
}

export const tokenIn = (link: string) => decodeURIComponent(link.split("#")[1].replace(/^token=/, ""));

// ---------- TOTP (RFC 6238) ----------
const usedSteps = new Map<string, number>();

/** Sunucu aynı zaman adımını ikinci kez kabul etmez; kullanılmışsa bir sonraki adımı bekler. */
export async function totp(secret: string): Promise<string> {
  while ((usedSteps.get(secret) ?? -1) >= Math.floor(Date.now() / 30_000)) await sleep(1000);
  const step = Math.floor(Date.now() / 30_000);
  usedSteps.set(secret, step);
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  const bits = [...secret.replace(/[=\s]/g, "").toUpperCase()].map((c) => alphabet.indexOf(c).toString(2).padStart(5, "0")).join("");
  const key = Buffer.from((bits.match(/.{8}/g) ?? []).map((byte) => parseInt(byte, 2)));
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(step));
  const digest = createHmac("sha1", key).update(counter).digest();
  const offset = digest[19] & 0xf;
  return String((digest.readUInt32BE(offset) & 0x7fffffff) % 1_000_000).padStart(6, "0");
}

// ---------- API istemcisi ----------
/** Testlerin okuduğu yanıt alanları (uçlara göre yalnız bir kısmı dolu gelir). */
export type Body = {
  status?: string; code?: string; id?: string; accountId?: string; challengeId?: string; secret?: string;
  recoveryCodes?: string[]; deviceId?: string; deviceSecret?: string; library?: string; version?: number;
  profile?: { version?: number }; items?: Item[]; content?: Item[];
};
export type Item = { id: string; accountId: string };
export type Reply = { status: number; code?: string; body: Body };
type Options = { keep429?: boolean; noCsrf?: boolean; contentType?: string };

export class Api {
  private constructor(readonly context: APIRequestContext) {}

  static async create(): Promise<Api> {
    return new Api(await request.newContext({ baseURL: GATEWAY, extraHTTPHeaders: { Origin: WEB, "Accept-Language": "tr" } }));
  }

  private async csrf(): Promise<string> {
    const read = async () => (await this.context.storageState()).cookies.find((c) => c.name.endsWith("XSRF-TOKEN"))?.value;
    let token = await read();
    if (!token) {
      await this.context.get("/api/v1/auth/csrf");
      token = await read();
    }
    return token ?? "";
  }

  /** 429 (Gateway'in dakikalık Auth sınırı) gelirse bekleyip tekrarlar; `keep429` sınırın kendisini ölçen testler için. */
  async call(method: string, path: string, data?: unknown, options: Options = {}): Promise<Reply> {
    for (let attempt = 0; ; attempt++) {
      const headers: Record<string, string> = {};
      if (method !== "GET" && !options.noCsrf) headers["X-XSRF-TOKEN"] = await this.csrf();
      if (options.contentType) headers["Content-Type"] = options.contentType;
      const response = await this.context.fetch(path, { method, data, headers });
      if (response.status() === 429 && !options.keep429 && attempt < 2) {
        await sleep((Number(response.headers()["retry-after"]) || 30) * 1000 + 500);
        continue;
      }
      const text = await response.text();
      let body = {} as Body;
      try {
        if (text) body = JSON.parse(text) as Body;
      } catch {
        /* JSON olmayan yanıt */
      }
      return { status: response.status(), code: body.code, body };
    }
  }

  get = (path: string) => this.call("GET", path);
  post = (path: string, data?: unknown) => this.call("POST", path, data);
  put = (path: string, data?: unknown) => this.call("PUT", path, data);
  patch = (path: string, data?: unknown) => this.call("PATCH", path, data);
  del = (path: string) => this.call("DELETE", path);
  login = (identifier: string, password: string) => this.post("/api/v1/auth/login", { identifier, password });
}

/** Durum kodunu doğrular; düşerse hata kodu ve gövde de görünür. */
export function expectStatus(reply: Reply, ...statuses: number[]) {
  expect(statuses, `HTTP ${reply.status} ${JSON.stringify(reply.body)?.slice(0, 220)}`).toContain(reply.status);
}

/** API üzerinden kayıt ve e-postadaki kodla doğrulama. */
export async function register(api: Api, user: User = newUser()): Promise<User> {
  expectStatus(await api.post("/api/v1/auth/register", { ...user }), 200, 201, 202);
  const code = codeIn(await waitMail(user.email, /doğrulama kodu/i));
  expectStatus(await api.post("/api/v1/auth/email-verification/confirm", { email: user.email, code, password: user.password }), 200, 204);
  return user;
}

export async function signedIn(): Promise<{ api: Api; user: User; accountId: string }> {
  const api = await Api.create();
  const user = await register(api);
  expectStatus(await api.login(user.username, user.password), 200);
  const me = await api.get("/api/v1/auth/me");
  expectStatus(me, 200);
  return { api, user, accountId: me.body.accountId! };
}

/** TOTP açar (API); anahtar ve kurtarma kodlarını döner. */
export async function enableTotp(api: Api): Promise<{ secret: string; recoveryCodes: string[] }> {
  const setup = await api.post("/api/v1/auth/2fa/totp/setup");
  expectStatus(setup, 200, 201);
  const activate = await api.post("/api/v1/auth/2fa/totp/activate", { code: await totp(setup.body.secret!) });
  expectStatus(activate, 200);
  return { secret: setup.body.secret!, recoveryCodes: activate.body.recoveryCodes! };
}

// ---------- Yalnız yerel dev veritabanı ----------
/** Geçici test hesabına rol verir (ilk yönetici için API yoktur). */
export function grantRole(accountId: string, role: string) {
  if (!/^[0-9a-f-]{36}$/.test(accountId) || !/^[A-Z_]+$/.test(role)) throw new Error("geçersiz rol isteği");
  execFileSync("docker", ["exec", "ltz-dev-postgres-1", "sh", "-c",
    `psql -U "$POSTGRES_USER" -d auth_db -qc "insert into account_roles(account_id, role_id, granted_at) select '${accountId}', id, now() from roles where code = '${role}' on conflict do nothing"`]);
}

/** Yönetici oturumu: hesap aç, önce 2FA kur, sonra rol ver (2FA'sız rol verilen hesap giremiyor; bkz. admin.e2e.ts). */
export async function adminSession() {
  const { api: setup, user, accountId } = await signedIn();
  const { secret } = await enableTotp(setup);
  grantRole(accountId, "ADMIN");
  const api = await Api.create();
  const login = await api.login(user.username, user.password);
  expectStatus(login, 200);
  expectStatus(await api.post("/api/v1/auth/login/2fa", { challengeId: login.body.challengeId, code: await totp(secret) }), 200);
  return { api, user, accountId };
}

/** Geçerli 64x64 gri PNG üretir (CRC'ler dahil). */
export function makePng(size = 64): Buffer {
  const chunk = (type: string, data: Buffer) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const out = Buffer.alloc(body.length + 8);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc32(body), body.length + 4);
    return out;
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header.set([8, 0, 0, 0, 0], 8);
  const pixels = Buffer.concat(Array.from({ length: size }, () => Buffer.concat([Buffer.from([0]), Buffer.alloc(size, 128)])));
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk("IHDR", header), chunk("IDAT", deflateSync(pixels)), chunk("IEND", Buffer.alloc(0))]);
}
// ---------- Arayüz ----------
export async function hydrated(page: Page) {
  await page.waitForFunction(() => Object.keys(document.querySelector("button") ?? {}).some((k) => k.startsWith("__reactProps")));
}

export async function uiLogin(page: Page, user: User) {
  await page.goto("/tr/giris");
  await hydrated(page);
  await page.getByLabel("E-posta veya kullanıcı adı").fill(user.username);
  await page.getByLabel("Şifre", { exact: true }).fill(user.password);
  await page.getByRole("button", { name: "Giriş yap", exact: true }).click();
}
