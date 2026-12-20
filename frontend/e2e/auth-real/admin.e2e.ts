import { expect, test } from "@playwright/test";
import { Api, adminSession, enableTotp, expectStatus, signedIn, waitMail, type Item } from "./helpers";

const A = "/api/v1/auth/admin";
const reason = "QA otomatik deneme";
let admin: Awaited<ReturnType<typeof adminSession>>;

test.beforeAll(async () => {
  admin = await adminSession();
});

test("normal üye yönetici uçlarına giremez (IDOR)", async () => {
  const { api } = await signedIn();
  expectStatus(await api.get(`${A}/accounts/${admin.accountId}`), 403);
  expectStatus(await api.post(`${A}/accounts/${admin.accountId}/status`, { status: "BANNED", reason }), 403);
  expectStatus(await api.get("/api/v1/user/admin/profiles/search?q=qa"), 403);
});

test("2FA'sız hesaba moderatör rolü verilemez", async () => {
  const { accountId } = await signedIn();
  const reply = await admin.api.post(`${A}/accounts/${accountId}/roles/grant`, { role: "MODERATOR", reason });
  expectStatus(reply, 409);
});

test("rol ver ve geri al", async () => {
  const { accountId } = await signedIn();
  expectStatus(await admin.api.get(`${A}/roles`), 200);
  expectStatus(await admin.api.post(`${A}/accounts/${accountId}/roles/grant`, { role: "CONTENT_CREATOR", reason }), 200, 204);
  expect(JSON.stringify((await admin.api.get(`${A}/accounts/${accountId}`)).body)).toContain("CONTENT_CREATOR");
  expectStatus(await admin.api.post(`${A}/accounts/${accountId}/roles/revoke`, { role: "CONTENT_CREATOR", reason }), 200, 204);
});

test("askıya al: oturum ve giriş düşer, posta gider; yeniden aç", async () => {
  const { accountId, api, user } = await signedIn();
  const status = (value: string) => admin.api.post(`${A}/accounts/${accountId}/status`, { status: value, reason });
  expectStatus(await status("SUSPENDED"), 200, 204);
  expectStatus(await api.post("/api/v1/auth/session/refresh"), 401, 403);
  expectStatus(await (await Api.create()).login(user.username, user.password), 401, 403);
  await waitMail(user.email, /askıya alındı/i);
  expectStatus(await status("ACTIVE"), 200, 204);
  expectStatus(await (await Api.create()).login(user.username, user.password), 200);
  await waitMail(user.email, /yeniden etkinleştirildi/i);
});

test("yaş: yönetici doğrulamayı geri alınca kullanıcı engellenir, engel kaldırılınca yeniden doğrulayabilir", async () => {
  const { accountId, api } = await signedIn();
  await enableTotp(api);
  const verify = () => api.post("/api/v1/auth/account/age-verification", { birthDate: "1990-01-01" });
  expectStatus(await verify(), 200, 204);
  expectStatus(await admin.api.post(`${A}/accounts/${accountId}/age-verification/revoke`, { reason }), 200, 204);
  await api.post("/api/v1/auth/session/refresh");
  expect((await verify()).code).toBe("AGE_VERIFICATION_BLOCKED");
  expectStatus(await admin.api.post(`${A}/accounts/${accountId}/age-verification/lift-block`, { reason }), 200, 204);
  expectStatus(await verify(), 200, 204);
});

test("destek talebiyle silme: biri reddedilir, biri onaylanınca giriş kapanır", async () => {
  const open = async () => {
    const session = await signedIn();
    const body = { message: reason, password: session.user.password };
    // Yalnız parolalı hesap kendi siler; destek talebi 2FA ya da Google/Steam bağlı hesap içindir.
    expect((await session.api.post("/api/v1/auth/account/deletion/support-request", body)).code).toBe("DELETION_SELF_SERVICE_AVAILABLE");
    const { recoveryCodes } = await enableTotp(session.api);
    expectStatus(await session.api.post("/api/v1/auth/account/deletion/support-request", { ...body, recoveryCode: recoveryCodes[0] }), 200, 201, 202);
    const list = await admin.api.get(`${A}/account-deletion-requests`);
    expectStatus(list, 200);
    const items = Array.isArray(list.body) ? (list.body as Item[]) : (list.body.items ?? list.body.content ?? []);
    return { ...session, requestId: items.find((item) => item.accountId === session.accountId)!.id };
  };
  const rejected = await open();
  expectStatus(await admin.api.post(`${A}/account-deletion-requests/${rejected.requestId}/reject`, { message: reason }), 200, 204);
  const approved = await open();
  expectStatus(await admin.api.post(`${A}/account-deletion-requests/${approved.requestId}/approve`, { message: reason }), 200, 204);
  expectStatus(await (await Api.create()).login(approved.user.username, approved.user.password), 401, 403);
  expectStatus(await admin.api.get(`${A}/account-deletions/pending`), 200);
});
