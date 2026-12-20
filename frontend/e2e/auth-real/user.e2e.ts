import { crc32, deflateSync } from "node:zlib";
import { expect, test } from "@playwright/test";
import { Api, expectStatus, signedIn, waitMail } from "./helpers";

const U = "/api/v1/user";
/** Geçerli 64x64 gri PNG üretir (CRC'ler dahil). */
function makePng(size = 64): Buffer {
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
const PNG = makePng();

/** Kayıt olayı User'a asenkron ulaşır; profil hazır olana kadar bekler. */
async function member() {
  const session = await signedIn();
  await expect.poll(async () => (await session.api.get(`${U}/me`)).status, { timeout: 30_000 }).toBe(200);
  return session;
}

test.describe("profil ve ayarlar", () => {
  test("düzenleme kaydolur; küfürlü/çok uzun değer ve eski sürüm reddedilir", async () => {
    const { api } = await member();
    const me = (await api.get(`${U}/me`)).body;
    const version = me.profile?.version ?? me.version;
    const patch = (body: object) => api.patch(`${U}/me/profile`, { version, ...body });
    expectStatus(await patch({ displayName: "amk" }), 400, 422);
    expectStatus(await patch({ displayName: "x".repeat(16) }), 400, 422);
    expectStatus(await patch({ bio: "x".repeat(501) }), 400, 422);
    expectStatus(await patch({ displayName: "QA Deneme", bio: "Merhaba", country: "TR" }), 200);
    expectStatus(await patch({ displayName: "Eski Surum" }), 409);
  });

  test("gizlilik, tercih, rıza kaydolur ve geri okunur", async () => {
    const { api } = await member();
    const privacy = (await api.get(`${U}/me/privacy`)).body;
    expectStatus(await api.put(`${U}/me/privacy`, { ...privacy, library: "PRIVATE" }), 200);
    expect((await api.get(`${U}/me/privacy`)).body.library).toBe("PRIVATE");
    const preferences = (await api.get(`${U}/me/preferences`)).body;
    expectStatus(await api.put(`${U}/me/preferences`, { ...preferences, theme: "DARK", locale: "en" }), 200);
    const consents = (await api.get(`${U}/me/consents`)).body;
    expectStatus(await api.put(`${U}/me/consents`, { version: consents.version, recommendation: true }), 200);
    expectStatus(await api.get(`${U}/me/onboarding`), 200);
    expectStatus(await api.get(`${U}/me/linked-accounts`), 200);
  });

  test("avatar: PNG yüklenir ve okunur, resim olmayan dosya reddedilir, silinir", async () => {
    const { api } = await member();
    const upload = (buffer: Buffer) => api.call("PUT", `${U}/me/avatar`, buffer, { contentType: "image/png" });
    const ok = await upload(PNG);
    expectStatus(ok, 200);
    const url = JSON.stringify(ok.body).match(/\/api\/v1\/user\/media\/[^"]+/)?.[0];
    expect(url, "yanıtta medya adresi yok").toBeTruthy();
    expect((await api.context.get(url!)).headers()["content-type"]).toMatch(/^image\//);
    expectStatus(await upload(Buffer.from("<script>alert(1)</script>")), 400, 415, 422);
    expectStatus(await api.del(`${U}/me/avatar`), 200, 204);
  });

  test("herkese açık profil e-posta sızdırmaz; arama bulur; misafir erişimi ayarı uygulanır", async () => {
    const { api, user, accountId } = await member();
    const guest = await Api.create();
    // Kullanıcı adı User'a Auth olayıyla sonradan ulaşır.
    await expect.poll(async () => (await guest.get(`${U}/profiles/by-username/${user.username}`)).status, { timeout: 60_000 }).toBe(200);
    const open = await guest.get(`${U}/profiles/by-username/${user.username}`);
    expectStatus(open, 200);
    expect(JSON.stringify(open.body)).not.toContain(user.email);
    const found = await api.get(`${U}/search?q=${user.username}`);
    expectStatus(found, 200);
    expect(JSON.stringify(found.body)).toContain(user.username);
    expectStatus(await api.post(`${U}/profiles/batch`, { userIds: [accountId] }), 200);
  });

  test("yetki: anonim /me 401, normal üye yönetici aramasına giremez", async () => {
    const { api } = await member();
    expectStatus(await (await Api.create()).get(`${U}/me`), 401);
    expectStatus(await api.get(`${U}/admin/profiles/search?q=qa`), 403);
  });
});

test.describe("mail ve iç uçlar", () => {
  test("auth, user, mail internal yolları Gateway'den erişilemez", async () => {
    const guest = await Api.create();
    for (const path of ["/internal/v1/service-tokens", "/internal/v1/notices", "/internal/v1/verification-codes", "/api/v1/mail/notices",
      "/api/v1/auth/internal/v1/accounts/x", "/api/v1/user/internal/v1/events"]) {
      const reply = await guest.call("POST", path, {});
      expect([401, 403, 404, 405], `${path} → ${reply.status}`).toContain(reply.status);
    }
  });

  test("dil tercihi İngilizce olunca bildirim postası İngilizce gelir", async () => {
    const { api, user } = await member();
    const preferences = (await api.get(`${U}/me/preferences`)).body;
    expectStatus(await api.put(`${U}/me/preferences`, { ...preferences, locale: "en" }), 200);
    const next = "Baska!Sifre654abc";
    expectStatus(await api.post("/api/v1/auth/password/change", { currentPassword: user.password, newPassword: next, newPasswordConfirmation: next }), 200, 204);
    const body = await waitMail(user.email, /password was changed/i);
    expect(body).toMatch(/password/i);
    expect(body, "İngilizce tercihte postada Türkçe metin var").not.toMatch(/parola/i);
  });
});
