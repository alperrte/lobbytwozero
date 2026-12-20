import { expect, test } from "@playwright/test";
import { Api, codeIn, enableTotp, expectStatus, linkIn, newUser, register, signedIn, tokenIn, totp, waitMail, type User } from "./helpers";

const AUTH = "/api/v1/auth";
const wrongPassword = "Yanlis!12345x";

test.describe("kayıt ve doğrulama", () => {
  test("yanlış kod reddedilir, doğrulanmamış hesap giremez, doğru kodla açılır, hoş geldin postası gelir", async () => {
    const api = await Api.create();
    const user = newUser();
    const confirm = (code: string) => api.post(`${AUTH}/email-verification/confirm`, { email: user.email, code, password: user.password });
    expectStatus(await api.post(`${AUTH}/register`, { ...user }), 200, 201, 202);
    const code = codeIn(await waitMail(user.email, /doğrulama kodu/i));
    expectStatus(await api.login(user.username, user.password), 401, 403);
    expectStatus(await confirm(code === "000000" ? "111111" : "000000"), 400, 401, 422);
    expectStatus(await confirm(code), 200, 204);
    expectStatus(await api.login(user.email, user.password), 200);
    await waitMail(user.email, /hoş geldin/i);
    expectStatus(await confirm(code), 400, 401, 409, 422);
  });

  test("küfürlü/geçersiz ad, zayıf şifre, alınmış ad reddedilir; e-posta varlığı sızmaz", async () => {
    const api = await Api.create();
    const base = newUser();
    const send = (patch: object) => api.post(`${AUTH}/register`, { ...base, ...patch });
    expectStatus(await send({ username: "amk_test" }), 400, 422);
    expectStatus(await send({ username: "a b" }), 400, 422);
    expectStatus(await send({ password: "12345678" }), 400, 422);
    const owner = await register(api);
    expectStatus(await api.post(`${AUTH}/register`, { ...newUser(), username: owner.username }), 409);
    const fresh = await api.post(`${AUTH}/register`, { ...newUser() });
    const taken = await api.post(`${AUTH}/register`, { ...newUser(), email: owner.email });
    expect(taken.status, "kayıtlı e-posta farklı yanıt veriyor (hesap varlığı sızıyor)").toBe(fresh.status);
  });
});

test.describe("oturum", () => {
  test("yanlış şifre ile bilinmeyen hesap aynı yanıtı verir", async () => {
    const api = await Api.create();
    const user = await register(api);
    const wrong = await api.login(user.username, wrongPassword);
    const unknown = await api.login("qa_yok_boyle_biri", wrongPassword);
    expectStatus(wrong, 401);
    expect([unknown.status, unknown.code]).toEqual([wrong.status, wrong.code]);
  });

  test("5 yanlış denemeden sonra doğru şifre de kilitlenir", async () => {
    const api = await Api.create();
    const user = await register(api);
    for (let i = 0; i < 5; i++) await api.login(user.username, wrongPassword);
    expectStatus(await api.call("POST", `${AUTH}/login`, { identifier: user.username, password: user.password }, { keep429: true }), 429);
  });

  test("CSRF'siz değiştiren istek reddedilir; anonim /me 401", async () => {
    const { api } = await signedIn();
    expectStatus(await api.call("POST", `${AUTH}/session/logout`, undefined, { noCsrf: true }), 403);
    expectStatus(await (await Api.create()).get(`${AUTH}/me`), 401);
  });

  test("oturum çerezleri HttpOnly; çıkıştan sonra yenileme olmaz", async () => {
    const { api } = await signedIn();
    const sensitive = (await api.context.storageState()).cookies.filter((c) => /access|refresh/i.test(c.name));
    expect(sensitive.length).toBeGreaterThanOrEqual(2);
    for (const cookie of sensitive) expect(cookie.httpOnly, cookie.name).toBe(true);
    expectStatus(await api.post(`${AUTH}/session/refresh`), 200, 204);
    expectStatus(await api.post(`${AUTH}/session/logout`), 200, 204);
    expectStatus(await api.get(`${AUTH}/me`), 401);
    expectStatus(await api.post(`${AUTH}/session/refresh`), 401, 403);
  });

  test("tüm cihazlardan çık diğer oturumu da düşürür", async () => {
    const { api, user } = await signedIn();
    const other = await Api.create();
    expectStatus(await other.login(user.username, user.password), 200);
    expectStatus(await api.post(`${AUTH}/session/logout-all`), 200, 204);
    expectStatus(await other.post(`${AUTH}/session/refresh`), 401, 403);
  });
});

test.describe("şifre ve e-posta", () => {
  test("sıfırlama: bağlantı tek kullanımlık, eski oturum ve şifre düşer, bildirim gelir; bilinmeyen adres aynı yanıt", async () => {
    const { api, user } = await signedIn();
    const guest = await Api.create();
    const known = await guest.post(`${AUTH}/password/forgot`, { email: user.email });
    const unknown = await guest.post(`${AUTH}/password/forgot`, { email: newUser().email });
    expect(unknown.status).toBe(known.status);
    const token = tokenIn(linkIn(await waitMail(user.email, /parola sıfırlama/i)));
    const next = "Yeni!Sifre987abc";
    const body = { token, newPassword: next, newPasswordConfirmation: next };
    expectStatus(await guest.post(`${AUTH}/password/reset`, body), 200, 204);
    expectStatus(await guest.post(`${AUTH}/password/reset`, body), 400, 401, 410);
    expectStatus(await api.post(`${AUTH}/session/refresh`), 401, 403);
    expectStatus(await guest.login(user.username, user.password), 401);
    expectStatus(await guest.login(user.username, next), 200);
    await waitMail(user.email, /parolan sıfırlandı/i);
  });

  test("değiştirme: yanlış mevcut şifre reddedilir, doğruyla değişir ve bildirim gelir", async () => {
    const { api, user } = await signedIn();
    const next = "Baska!Sifre654abc";
    const change = (currentPassword: string) => api.post(`${AUTH}/password/change`, { currentPassword, newPassword: next, newPasswordConfirmation: next });
    expectStatus(await change(wrongPassword), 400, 401, 403);
    expectStatus(await change(user.password), 200, 204);
    expectStatus(await (await Api.create()).login(user.username, next), 200);
    await waitMail(user.email, /parolan değiştirildi/i);
  });

  test("e-posta değiştirme: yeni adrese kod, ESKİ adrese bildirim, yeni adresle giriş", async () => {
    const { api, user } = await signedIn();
    const next = newUser().email;
    expectStatus(await api.post(`${AUTH}/email/change`, { newEmail: next, password: wrongPassword }), 400, 401, 403);
    expectStatus(await api.post(`${AUTH}/email/change`, { newEmail: next, password: user.password }), 200, 202, 204);
    const code = codeIn(await waitMail(next, /kod/i));
    expectStatus(await api.post(`${AUTH}/email/change/confirm`, { code }), 200, 204);
    await waitMail(user.email, /e-posta adresi değişti/i);
    const guest = await Api.create();
    expectStatus(await guest.login(user.email, user.password), 401);
    expectStatus(await guest.login(next, user.password), 200);
  });
});

test.describe("iki aşamalı doğrulama", () => {
  test("aç, girişte kod ister, yanlış/tekrar kod reddedilir, kurtarma kodu tek kullanımlık, kapat", async () => {
    const { api, user } = await signedIn();
    const { secret, recoveryCodes } = await enableTotp(api);
    await waitMail(user.email, /iki adımlı doğrulama açıldı/i);
    const challenge = async () => {
      const client = await Api.create();
      const login = await client.login(user.username, user.password);
      expectStatus(login, 200);
      expect(login.body.status).toMatch(/MFA|TWO_FACTOR/);
      expectStatus(await client.get(`${AUTH}/me`), 401);
      const solve = (factor: object) => client.post(`${AUTH}/login/2fa`, { challengeId: login.body.challengeId, ...factor });
      return { client, solve };
    };
    const first = await challenge();
    const code = await totp(secret);
    expectStatus(await first.solve({ code: code === "000000" ? "111111" : "000000" }), 400, 401);
    expectStatus(await first.solve({ code }), 200);
    const second = await challenge();
    expectStatus(await second.solve({ code }), 400, 401);
    expectStatus(await second.solve({ recoveryCode: recoveryCodes[0] }), 200);
    await waitMail(user.email, /kurtarma kodu kullanıldı/i);
    const third = await challenge();
    expectStatus(await third.solve({ recoveryCode: recoveryCodes[0] }), 400, 401);
    const disable = (factor: object) => second.client.post(`${AUTH}/2fa/totp/disable`, { password: user.password, ...factor });
    expectStatus(await disable({ code: "000000" }), 400, 401, 403);
    expectStatus(await disable({ recoveryCode: recoveryCodes[1] }), 200, 204);
    await waitMail(user.email, /iki adımlı doğrulama kapatıldı/i);
    const plain = await (await Api.create()).login(user.username, user.password);
    expect(plain.body.status).toBe("AUTHENTICATED");
  });
});

test.describe("yaş ve cihaz", () => {
  const verify = (api: Api, birthDate: string) => api.post(`${AUTH}/account/age-verification`, { birthDate });

  test("2FA'sız hesap yaş doğrulayamaz; 18 yaş altı ve geçersiz tarih reddedilir; yetişkin doğrulanır ve geri alabilir", async () => {
    const plain = await signedIn();
    const denied = await verify(plain.api, "1990-01-01");
    expect([denied.status, denied.code]).toEqual([403, "STEP_UP_REQUIRED"]);
    const member = await signedIn();
    await enableTotp(member.api);
    expect((await verify(member.api, `${new Date().getFullYear() - 15}-01-01`)).code).toBe("AGE_NOT_ELIGIBLE");
    expect((await verify(member.api, "2090-01-01")).code).toBe("INVALID_BIRTH_DATE");
    expectStatus(await verify(member.api, "1990-01-01"), 200, 204);
    expectStatus(await member.api.del(`${AUTH}/account/age-verification`), 200, 204);
  });

  test("güvenilir cihaz: bağla, listele, belirteç al, iptalden sonra alınamaz", async () => {
    const { api, user } = await signedIn();
    const bind = await api.post(`${AUTH}/devices`, { label: "QA cihaz", password: user.password });
    expectStatus(bind, 200, 201);
    const deviceId = bind.body.deviceId ?? bind.body.id;
    const deviceSecret = bind.body.deviceSecret ?? bind.body.secret;
    expectStatus(await api.get(`${AUTH}/devices`), 200);
    const token = () => api.post(`${AUTH}/devices/token`, { deviceId, deviceSecret });
    expectStatus(await token(), 200);
    expectStatus(await api.del(`${AUTH}/devices/${deviceId}`), 200, 204);
    expectStatus(await token(), 401, 403);
  });
});

test.describe("hesap silme", () => {
  const requestDeletion = async (api: Api, user: User) => {
    expectStatus(await api.post(`${AUTH}/account/deletion/request`, { password: user.password }), 200, 202, 204);
    return tokenIn(linkIn(await waitMail(user.email, /hesap silme onayı/i)));
  };
  const confirm = (api: Api, token: string, username: string) => api.post(`${AUTH}/account/deletion/confirm`, { token, username });

  test("yanlış şifre ve yanlış kullanıcı adı reddedilir; onayla oturum kapanır, giriş olmaz", async () => {
    const { api, user } = await signedIn();
    expectStatus(await api.post(`${AUTH}/account/deletion/request`, { password: wrongPassword }), 400, 401, 403);
    const token = await requestDeletion(api, user);
    expectStatus(await confirm(api, token, "baskasi"), 400, 403, 409, 422);
    expectStatus(await confirm(api, token, user.username), 200, 202, 204);
    expectStatus(await (await Api.create()).login(user.username, user.password), 401, 403);
  });

  test("bekleme süresinde silmeden vazgeçilebilir (dev'de süre 0 ise düşer)", async () => {
    const { api, user } = await signedIn();
    const token = await requestDeletion(api, user);
    expectStatus(await confirm(api, token, user.username), 200, 202, 204);
    const guest = await Api.create();
    expectStatus(await guest.post(`${AUTH}/account/deletion/cancel`, { identifier: user.username, password: user.password }), 200, 204);
    expectStatus(await guest.login(user.username, user.password), 200);
    await waitMail(user.email, /silme talebin iptal/i);
  });
});
