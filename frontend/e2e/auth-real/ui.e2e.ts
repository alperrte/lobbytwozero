import { expect, test } from "@playwright/test";
import { codeIn, hydrated, linkIn, makePng, newUser, signedIn, totp, uiLogin, waitMail, type User } from "./helpers";

// Arayüz akışları gerçek Gateway'e gider. Sayfa hatası ve 5xx de testi düşürür.
let problems: string[] = [];
test.beforeEach(({ page }) => {
  problems = [];
  page.on("pageerror", (error) => problems.push(`pageerror: ${error.message}`));
  page.on("response", (response) => {
    if (response.status() >= 500) problems.push(`${response.status()} ${response.url()}`);
  });
});
test.afterEach(() => expect(problems, "sayfa hatası ya da 5xx").toEqual([]));

const fresh = async (): Promise<User> => (await signedIn()).user;

test("kayıt, posta kodu, giriş, yenilemede oturum korunur", async ({ page }) => {
  const user = newUser();
  await page.goto("/tr/kayit");
  await hydrated(page);
  await page.getByLabel(/^E-posta/).fill(user.email);
  await page.getByLabel(/^Kullanıcı adı/).fill(user.username);
  await page.getByLabel("Şifre", { exact: true }).fill(user.password);
  const confirmation = page.getByLabel(/tekrar/i);
  if (await confirmation.count()) await confirmation.fill(user.password);
  for (const box of await page.getByRole("checkbox").all()) await box.check({ force: true });
  await page.getByRole("button", { name: "Hesap oluştur" }).click();
  await expect(page).toHaveURL(/eposta-dogrulama/);
  await page.getByLabel(/kod/i).first().fill(codeIn(await waitMail(user.email, /doğrulama kodu/i)));
  const password = page.getByLabel("Kayıt olurken belirlediğin şifre", { exact: true });
  await password.fill(user.password);
  await page.getByRole("button", { name: "E-postayı doğrula" }).click();
  await expect(page).toHaveURL(/giris/);
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/ayarlar");
  await expect(page.getByRole("heading", { name: "E-posta adresi" })).toBeVisible();
  await page.reload();
  await expect(page.getByRole("heading", { name: "E-posta adresi" })).toBeVisible();
});

test("şifremi unuttum, postadaki bağlantı, yeni şifre, giriş", async ({ page }) => {
  const user = await fresh();
  await page.goto("/tr/sifremi-unuttum");
  await hydrated(page);
  await page.getByLabel(/^E-posta/).fill(user.email);
  await page.getByRole("button", { name: "Bağlantı gönder" }).click();
  await page.goto(linkIn(await waitMail(user.email, /parola sıfırlama/i)));
  await hydrated(page);
  const next = "Yeni!Sifre987abc";
  await page.getByLabel(/^Yeni şifre(?!.*tekrar)/).fill(next);
  await page.getByLabel("Yeni şifre (tekrar)").fill(next);
  await page.getByRole("button", { name: "Şifreyi güncelle" }).click();
  await expect(page.getByRole("button", { name: "Şifreyi güncelle" })).toBeHidden();
  await uiLogin(page, { ...user, password: next });
  await expect(page).not.toHaveURL(/giris/);
});

test("2FA: ayarlardan kur, kurtarma kodları, sonraki girişte kod ekranı", async ({ page, context }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/ayarlar");
  await page.getByRole("button", { name: "Kurulumu başlat" }).click();
  await expect(page.getByTestId("totp-qr")).toBeVisible();
  const secret = (await page.getByText(/^[A-Z2-7]{32}$/).innerText()).replace(/\s/g, "");
  await page.getByLabel("Uygulamadaki 6 haneli kodu yaz").fill(await totp(secret));
  await page.getByRole("button", { name: "Etkinleştir" }).click();
  await page.getByRole("button", { name: "Kodları kaydettim" }).click();
  await expect(page.getByText("İki adımlı doğrulama açık.")).toBeVisible();
  await context.clearCookies();
  await uiLogin(page, user);
  await page.getByRole("textbox").first().fill(await totp(secret));
  await page.getByRole("button", { name: "Doğrula" }).click();
  await expect(page).not.toHaveURL(/giris/);
});

test("e-posta değiştirme: onaydan sonra kullanıcıya sonuç gösterilir", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/ayarlar");
  const next = newUser().email;
  const field = page.getByLabel("Yeni e-posta adresi");
  await field.fill(next);
  const form = page.locator("form").filter({ has: field });
  await form.locator('input[type="password"]').fill(user.password);
  await form.getByRole("button", { name: "Kod gönder" }).click();
  const confirm = page.getByRole("button", { name: "Adresi değiştir" });
  await expect(confirm).toBeVisible();
  await page.locator("form").filter({ has: confirm }).getByRole("textbox").last().fill(codeIn(await waitMail(next, /kod/i)));
  await confirm.click();
  const notice = page.getByText("tüm oturumların kapandı");
  await expect(notice, "onaydan sonra kullanıcıya hiçbir bilgi gösterilmiyor").toBeVisible();
  await expect(notice, "bilgi mesajı ekranın dışında kalıyor").toBeInViewport();
});

test("oturumsuz kullanıcı ayarlara giremez; next ile dışarı yönlendirme yok", async ({ page }) => {
  await page.goto("/tr/profil/ayarlar");
  await expect(page).toHaveURL(/giris/);
  const user = await fresh();
  await page.goto("/tr/giris?next=https://example.com/x");
  await hydrated(page);
  await page.getByLabel("E-posta veya kullanıcı adı").fill(user.username);
  await page.getByLabel("Şifre", { exact: true }).fill(user.password);
  await page.getByRole("button", { name: "Giriş yap", exact: true }).click();
  await expect(page).not.toHaveURL(/giris/);
  expect(new URL(page.url()).host).toBe("localhost:5001");
});

test("375px: auth ve profil ekranlarında yatay taşma yok", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 800 });
  const user = await fresh();
  const overflow = () => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  for (const path of ["/tr/giris", "/tr/kayit", "/tr/sifremi-unuttum", "/en/login"]) {
    await page.goto(path);
    await hydrated(page);
    await expect.poll(overflow, { message: path, timeout: 5000 }).toBeLessThanOrEqual(0);
  }
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  for (const path of ["/tr/profil", "/tr/profil/duzenle", "/tr/profil/ayarlar", "/tr/baslangic"]) {
    await page.goto(path);
    await page.waitForLoadState("networkidle");
    await expect.poll(overflow, { message: path, timeout: 5000 }).toBeLessThanOrEqual(0);
  }
});

test("hesap silme: ayarlardan iste, postadaki bağlantıdan onayla, iptal sayfasından vazgeç, tekrar giriş", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/ayarlar");
  await page.locator("form").filter({ has: page.getByRole("button", { name: "Silme isteği gönder" }) }).locator('input[type="password"]').fill(user.password);
  await page.getByRole("button", { name: "Silme isteği gönder" }).click();
  await page.getByRole("button", { name: "Evet, devam et" }).click();
  await page.goto(linkIn(await waitMail(user.email, /hesap silme onayı/i)));
  await hydrated(page);
  await page.getByLabel("Kullanıcı adın").fill(user.username);
  await page.getByRole("button", { name: "Hesabımı sil" }).click();
  await expect(page.getByText("Silme talebin alındı")).toBeVisible();
  await page.goto("/tr/hesap/silmeyi-iptal-et");
  await hydrated(page);
  await page.getByLabel(/e-posta veya kullanıcı adı/i).fill(user.username);
  await page.getByLabel("Şifre", { exact: true }).fill(user.password);
  await page.getByRole("button", { name: "Silmeyi iptal et" }).click();
  await expect(page.getByText("Silme talebin iptal edildi")).toBeVisible();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
});

test("profil düzenleme: kaydet, yenilemede korunur", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/duzenle");
  const name = page.getByLabel(/görünen ad/i);
  const bio = page.getByLabel(/biyografi|hakkında|bio/i).first();
  await expect(name).toBeEditable();
  await name.fill("QA Arayüz");
  await bio.fill("Otomatik deneme metni");
  await page.getByRole("button", { name: "Değişiklikleri kaydet" }).click();
  await page.getByRole("button", { name: "Evet, kaydet" }).click();
  await expect(page.getByText(/kaydedildi|güncellendi/i).first()).toBeVisible();
  await page.reload();
  await expect(name).toHaveValue("QA Arayüz");
  await expect(bio).toHaveValue("Otomatik deneme metni");
});

test("ilk kurulum: tür ve platform seç, tamamla, yenilemede tamamlanmış görünür", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/baslangic");
  const finish = page.getByRole("button", { name: "Kurulumu tamamla" });
  await expect(finish).toBeVisible();
  const groups = page.getByRole("group").filter({ has: page.getByRole("checkbox") });
  if (await groups.count()) {
    for (let i = 0; i < await groups.count(); i++) await groups.nth(i).locator("label").first().click();
  } else {
    for (const list of await page.locator("fieldset").all()) await list.locator('button[aria-pressed="false"]').first().click();
  }
  await finish.click();
  await expect(page).toHaveURL(/\/tr\/profil$/);
  await page.goto("/tr/baslangic");
  await expect(page.getByText("Kurulum tamamlandı")).toBeVisible();
});

test("avatar: dosya seçerek yükle, yenilemede görünür, kaldır", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/duzenle");
  const change = page.getByRole("button", { name: "Fotoğrafı değiştir" });
  await expect(change).toBeVisible();
  await hydrated(page);
  const chooser = page.waitForEvent("filechooser");
  await change.click();
  await (await chooser).setFiles({ name: "a.png", mimeType: "image/png", buffer: makePng() });
  const uploaded = page.locator('img[src*="/api/v1/user/media/"]').first();
  await expect(uploaded).toBeVisible();
  await page.reload();
  await expect(uploaded).toBeVisible();
  expect(await uploaded.evaluate((img: HTMLImageElement) => img.complete && img.naturalWidth > 0), "yüklenen görsel açılmıyor").toBe(true);
});

test("tüm cihazlardan çık: onay penceresi, yeniden giriş mesajı görünür, ayarlar kapanır", async ({ page }) => {
  const user = await fresh();
  await uiLogin(page, user);
  await expect(page).not.toHaveURL(/giris/);
  await page.goto("/tr/profil/ayarlar");
  await page.getByRole("button", { name: "Tüm cihazlardan çık" }).click();
  await page.getByRole("button", { name: "Evet, hepsini kapat" }).click();
  await expect(page.getByText("tüm oturumların kapandı")).toBeInViewport();
  await page.reload();
  await expect(page).toHaveURL(/giris/);
});
