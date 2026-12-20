import path from "node:path";
import { expect, test, type Browser, type BrowserContext, type Locator, type Page } from "@playwright/test";
import tr from "../src/shared/lib/i18n/messages/tr.json";
import { productName } from "../src/features/hardware/schemas/spec-profile";
import type { Product as HardwareProduct } from "../src/features/hardware/types/hardware";
import { chooseOption } from "./fixtures/select";

/**
 * Donanım incelemesi ve kampanya gönderisi rapor moderasyonunun canlı uçtan uca kabulü.
 * Sahte yanıt, `page.route` ya da arayüz durumu müdahalesi yoktur; her adım çalışan yığına gider.
 * Test yalnız kendi oluşturduğu içerik ve moderasyon kayıtları üzerinde işlem yapar.
 */

const frontendUrl = process.env.LTZ_LIVE_BASE_URL ?? "http://localhost:5001";
const gatewayUrl = process.env.LTZ_LIVE_GATEWAY_URL ?? "http://localhost:5080";

const requiredEnv = [
  "LTZ_LIVE_ADMIN_EMAIL", "LTZ_LIVE_ADMIN_PASSWORD",
  "LTZ_LIVE_USER_A_EMAIL", "LTZ_LIVE_USER_A_PASSWORD",
  "LTZ_LIVE_USER_B_EMAIL", "LTZ_LIVE_USER_B_PASSWORD"
] as const;
const missingEnv = requiredEnv.filter((name) => !process.env[name]);

const marker = `E2E-HWMOD-${Date.now()}`;

type Session = { context: BrowserContext; page: Page };
type Product = { id: string; model: string; name: string };
type ReviewSummary = { ratedReviews: number; averageRating: number | null };
type Review = { id: string; body: string; status: string };
type Deal = { id: string; title: string; body: string };
type CaseRow = { id: string; targetId: string; status: string };
type Notification = {
  id: string;
  type: string;
  subjectId: string;
  actorId: string | null;
  read: boolean;
  hardware?: { productName?: string; dealTitle?: string };
};

let admin: Session;
let owner: Session;
let reporter: Session;

/** Tam koşuda sonraki senaryoların tekillik denetimi için kaldırılan içerikler. */
const removed: { type: string; subjectId: string; body: string }[] = [];

async function signIn(browser: Browser, email: string, password: string): Promise<Session> {
  const context = await browser.newContext({ baseURL: frontendUrl, locale: "tr-TR" });
  const page = await context.newPage();
  await page.goto("/tr/giris");
  await page.getByLabel(tr.Auth.login.identifier, { exact: true }).fill(email);
  await page.getByLabel(tr.Auth.login.password, { exact: true }).fill(password);
  await page.getByRole("button", { name: tr.Auth.login.submit, exact: true }).click();
  await page.waitForURL((url) => !url.pathname.endsWith("/giris"), { timeout: 60000 });
  return { context, page };
}

async function csrfHeader(context: BrowserContext): Promise<Record<string, string>> {
  await context.request.get(`${gatewayUrl}/api/v1/auth/csrf`);
  const token = (await context.cookies(gatewayUrl)).find((cookie) => /XSRF-TOKEN$/.test(cookie.name))?.value;
  return token ? { "X-XSRF-TOKEN": token } : {};
}

/** Oturum çerezleriyle gerçek gateway isteği; access token dolduysa (60 sn) oturumu yenileyip tekrarlar. */
async function api<T = unknown>(session: Session, method: string, route: string, data?: unknown) {
  const { context } = session;
  const send = async () => context.request.fetch(`${gatewayUrl}${route}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      Origin: frontendUrl,
      ...(method === "GET" ? {} : await csrfHeader(context))
    },
    data
  });
  let response = await send();
  for (let attempt = 0; response.status() === 401 && attempt < 3; attempt += 1) {
    await context.request.post(`${gatewayUrl}/api/v1/auth/session/refresh`, {
      headers: { Origin: frontendUrl, ...(await csrfHeader(context)) }
    });
    await new Promise((resolve) => setTimeout(resolve, 500));
    response = await send();
  }
  const text = await response.text();
  return { status: response.status(), text, body: (text ? JSON.parse(text) : undefined) as T };
}

async function shot(page: Page, name: string) {
  const file = path.join(test.info().project.outputDir, "screenshots", `${name}.png`);
  await page.screenshot({ path: file, fullPage: false, animations: "disabled" });
}

/** A'nın değerlendirmediği ve hiç yorumu olmayan aktif katalog ürünü. */
const usedProducts = new Set<string>();
async function freshProduct(): Promise<Product> {
  const mine = await api<{ items: { productId: string }[] }>(owner, "GET", "/api/v1/hardware/reviews/mine?page=0&size=50");
  expect(mine.status).toBe(200);
  const reviewed = new Set(mine.body.items.map((item) => item.productId));
  for (let attempt = 0; attempt < 10; attempt += 1) {
    const pageNumber = Math.floor(Math.random() * 200);
    const list = await api<{ items: Pick<HardwareProduct, "id" | "model" | "brands">[] }>(
      owner, "GET", `/api/v1/hardware/catalog/products?page=${pageNumber}&size=20`);
    expect(list.status).toBe(200);
    for (const item of list.body.items) {
      if (reviewed.has(item.id) || usedProducts.has(item.id)) continue;
      const reviews = await reviewsOf(owner, item.id);
      if (reviews.items.length > 0) continue;
      usedProducts.add(item.id);
      // Bildirim, ürün sayfasındaki başlıkla aynı adı (marka + model) taşır.
      return { id: item.id, model: item.model, name: productName(item) };
    }
  }
  throw new Error("Yorumsuz aktif ürün bulunamadı.");
}

async function showReviews(page: Page, name: string) {
  await page.locator("section#reviews").evaluate((node) => node.scrollIntoView({ block: "start" }));
  await shot(page, name);
}

async function reviewsOf(session: Session, productId: string) {
  const response = await api<{ items: Review[]; summary: ReviewSummary }>(
    session, "GET", `/api/v1/hardware/catalog/products/${productId}/reviews?page=0&size=20`);
  expect(response.status).toBe(200);
  return response.body;
}

async function createReview(session: Session, productId: string, body: string, rating: number): Promise<Review> {
  const response = await api<Review>(session, "POST", `/api/v1/hardware/catalog/products/${productId}/reviews`, { body, rating });
  expect(response.status, "inceleme oluşturma").toBe(201);
  return response.body;
}

async function createDeal(title: string, body: string): Promise<Deal> {
  const response = await api<Deal>(owner, "POST", "/api/v1/hardware/deal-posts", { category: "HARDWARE", title, body });
  expect(response.status, "kampanya oluşturma (günlük sınır: yazar başına 10)").toBe(201);
  return response.body;
}

function reviewArticle(page: Page, body: string) {
  return page.locator("section#reviews article").filter({ hasText: body });
}

async function openProduct(session: Session, productId: string) {
  await session.page.goto(`/tr/donanimlar/${productId}`);
  await expect(session.page.getByRole("heading", { name: tr.Hardware.reviews.title })).toBeVisible({ timeout: 60000 });
}

/** Rapor penceresini açık sayfadan doldurup gönderir. */
async function submitReviewReport(page: Page, body: string, details: string) {
  await reviewArticle(page, body).getByRole("button", { name: tr.Hardware.reviews.report, exact: true }).click();
  const dialog = page.getByRole("dialog", { name: tr.Hardware.reviews.report });
  await chooseOption(dialog.getByRole("combobox"), "SPAM");
  await dialog.locator('textarea[name="details"]').fill(details);
  await dialog.getByRole("button", { name: tr.Hardware.reviews.report, exact: true }).click();
  return dialog;
}

async function searchDeals(page: Page, query: string) {
  await page.goto("/tr/donanimlar/kampanyalar");
  const search = page.getByRole("search").getByRole("searchbox");
  await expect(search).toBeVisible({ timeout: 60000 });
  await search.fill(query);
  await search.press("Enter");
  await page.waitForURL((url) => url.searchParams.get("q") === query);
}

async function submitDealReport(page: Page, title: string, details: string) {
  await page.locator("article").filter({ hasText: title })
    .getByRole("button", { name: tr.Hardware.deals.report.action, exact: true }).click();
  const dialog = page.getByRole("dialog", { name: tr.Hardware.deals.report.title });
  await chooseOption(dialog.getByRole("combobox"), "SUSPICIOUS_LINK");
  await dialog.locator('textarea[name="details"]').fill(details);
  await dialog.getByRole("button", { name: tr.Hardware.deals.report.send, exact: true }).click();
  return dialog;
}

/** Vaka, hardware outbox teslimi sonrası kuyruğa düşer; liste yenilenerek beklenir. */
async function openCase(targetId: string): Promise<Locator> {
  const page = admin.page;
  await page.goto("/tr/yonetim/moderasyon");
  await expect(page.getByRole("heading", { name: tr.AdminModeration.title })).toBeVisible({ timeout: 60000 });
  const item = page.locator(`li[data-case-target-id="${targetId}"]`);
  await expect(async () => {
    await page.getByRole("button", { name: tr.AdminModeration.refresh, exact: true }).click();
    await expect(item).toBeVisible({ timeout: 3000 });
  }).toPass({ timeout: 60000 });
  await item.scrollIntoViewIfNeeded();
  return item;
}

async function removeCase(item: Locator, targetType: "HARDWARE_REVIEW" | "DEAL_POST", shotName: string) {
  const page = admin.page;
  const texts = tr.AdminModeration.hardware;
  await item.getByLabel(tr.AdminModeration.reason).fill(`${marker} kural ihlali`);
  await item.getByRole("button", { name: texts.actions.HIDE, exact: true }).click();
  const confirm = page.getByRole("dialog", { name: texts.confirm.title[targetType] });
  await expect(confirm).toBeVisible();
  await shot(page, `${shotName}-onay`);
  await confirm.getByRole("button", { name: texts.confirm.accept, exact: true }).click();
  await expect(page.getByText(tr.AdminModeration.accepted)).toBeVisible();
  await expect(item).toHaveAttribute("data-case-status", "RESOLVED", { timeout: 60000 });
  await expect(item).toContainText(texts.status.RESOLVED);
  await shot(page, `${shotName}-kaldirildi`);
}

async function dismissCase(item: Locator, shotName: string) {
  const texts = tr.AdminModeration.hardware;
  await item.getByLabel(tr.AdminModeration.reason).fill(`${marker} ihlal yok`);
  await item.getByRole("button", { name: texts.actions.DISMISS, exact: true }).click();
  await expect(item).toHaveAttribute("data-case-status", "DISMISSED", { timeout: 60000 });
  await expect(item).toContainText(texts.status.DISMISSED);
  await shot(admin.page, `${shotName}-reddedildi`);
}

/**
 * Kaldırılmış içeriği geri yükler. Karar hardware-service'e teslim edilince içerik yeniden VISIBLE olur ve vaka,
 * Community RESTORE semantiğiyle aynı biçimde yeniden `OPEN` olur (yeni karar verilebilir).
 */
async function restoreCase(item: Locator, shotName: string) {
  const texts = tr.AdminModeration.hardware;
  await item.getByLabel(tr.AdminModeration.reason).fill(`${marker} hatalı kaldırma`);
  await item.getByRole("button", { name: texts.actions.RESTORE, exact: true }).click();
  await expect(item).toHaveAttribute("data-case-status", "OPEN", { timeout: 60000 });
  await expect(item).toContainText(texts.status.OPEN);
  await expect(item.getByRole("button", { name: texts.actions.HIDE, exact: true })).toBeVisible();
  await expect(item.getByRole("alert")).toHaveCount(0);
  await shot(admin.page, `${shotName}-geri-yuklendi`);
}

async function notificationsOfOwner() {
  const response = await api<{ items: Notification[] }>(owner, "GET", "/api/v1/notification/notifications?limit=50");
  expect(response.status).toBe(200);
  return { items: response.body.items, text: response.text };
}

async function removalNotifications(type: string, subjectId: string) {
  return (await notificationsOfOwner()).items.filter((item) => item.type === type && item.subjectId === subjectId);
}

const bellOf = (page: Page) => page.locator("header").getByRole("button", { name: /^Bildirimler/ });

/** Sayfayı yükler, bildirim listesinin gelmesini bekler ve zildeki okunmamış sayısını döner. */
async function loadAndCountUnread(page: Page, route?: string) {
  const loaded = page.waitForResponse(
    (response) => response.url().includes("/api/v1/notification/notifications?") && response.ok(), { timeout: 60000 });
  if (route) await page.goto(route);
  else await page.reload();
  const items = ((await (await loaded).json()) as { items: Notification[] }).items;
  const expected = items.filter((item) => !item.read).length;
  const bell = bellOf(page);
  await expect(bell).toHaveAttribute("aria-label", expected > 0
    ? tr.Navbar.notifications.labelWithCount.replace("{count}", String(expected))
    : tr.Navbar.notifications.label);
  return expected;
}

async function openBell(page: Page) {
  await bellOf(page).click();
  const panel = page.locator(`section[aria-label="${tr.Navbar.notifications.title}"]`);
  await expect(panel).toBeVisible();
  return panel;
}

/** A'ya tek bildirim düştüğünü, sayacın arttığını, yenilemeden sonra kaldığını ve hedefe götürdüğünü doğrular. */
async function verifyRemovalNotification(options: {
  type: "HARDWARE_REVIEW_REMOVED" | "DEAL_POST_REMOVED";
  subjectId: string;
  title: string;
  body: string;
  unreadBefore: number;
  targetPath: string;
  shotName: string;
}) {
  const { type, subjectId, title, body, unreadBefore, targetPath, shotName } = options;
  await expect.poll(async () => (await removalNotifications(type, subjectId)).length, { timeout: 60000 }).toBe(1);
  const page = owner.page;
  const unread = await loadAndCountUnread(page);
  expect(unread, "okunmamış sayısı artmalı").toBeGreaterThan(unreadBefore);
  let panel = await openBell(page);
  let entry = panel.locator("li > button").filter({ hasText: body });
  await expect(entry).toHaveCount(1);
  await expect(entry).toContainText(title);
  await shot(page, `${shotName}-bildirim`);

  await loadAndCountUnread(page);
  panel = await openBell(page);
  entry = panel.locator("li > button").filter({ hasText: body });
  await expect(entry, "bildirim yenilemeden sonra kalmalı").toHaveCount(1);
  await entry.click();
  await page.waitForURL((url) => url.pathname === targetPath, { timeout: 60000 });
  removed.push({ type, subjectId, body });
}

test.describe("Donanım moderasyonu canlı kabul", () => {
  test.describe.configure({ mode: "serial" });
  test.skip(missingEnv.length > 0, `Canlı test için eksik ortam değişkenleri: ${missingEnv.join(", ")}`);

  test.beforeAll(async ({ browser }) => {
    const value = (name: (typeof requiredEnv)[number]) => process.env[name] ?? "";
    admin = await signIn(browser, value("LTZ_LIVE_ADMIN_EMAIL"), value("LTZ_LIVE_ADMIN_PASSWORD"));
    owner = await signIn(browser, value("LTZ_LIVE_USER_A_EMAIL"), value("LTZ_LIVE_USER_A_PASSWORD"));
    reporter = await signIn(browser, value("LTZ_LIVE_USER_B_EMAIL"), value("LTZ_LIVE_USER_B_PASSWORD"));
  });

  test.afterAll(async () => {
    await Promise.all([admin, owner, reporter].map((session) => session?.context.close()));
  });

  test("HW-E2E-01 raporlanan inceleme kaldırılır, istatistik güncellenir, sahibine bildirim gider", async () => {
    const product = await freshProduct();
    const body = `${marker} HW01 sahibin incelemesi`;
    const otherBody = `${marker} HW01 ikinci kullanıcının incelemesi`;
    const review = await createReview(owner, product.id, body, 1);
    await createReview(reporter, product.id, otherBody, 5);
    test.info().annotations.push({ type: "veri", description: `ürün ${product.id} inceleme ${review.id}` });

    const before = (await reviewsOf(reporter, product.id)).summary;
    expect(before.ratedReviews).toBe(2);
    expect(Number(before.averageRating)).toBe(3);

    await openProduct(reporter, product.id);
    await expect(reviewArticle(reporter.page, body)).toHaveCount(1);
    await showReviews(reporter.page, "hw01-b-once");
    const details = `${marker} HW01 rapor ayrıntısı`;
    const dialog = await submitReviewReport(reporter.page, body, details);
    await expect(dialog.getByText(tr.Hardware.reviews.reportSaved)).toBeVisible();

    const unreadBefore = await loadAndCountUnread(owner.page, "/tr");
    expect(await removalNotifications("HARDWARE_REVIEW_REMOVED", product.id)).toHaveLength(0);

    const item = await openCase(review.id);
    await expect(item).toHaveAttribute("data-case-target-type", "HARDWARE_REVIEW");
    await expect(item).toHaveAttribute("data-case-status", "OPEN");
    await expect(item).toContainText(tr.AdminModeration.hardware.type.HARDWARE_REVIEW);
    await expect(item).toContainText(product.model);
    await expect(item).toContainText(body);
    await expect(item).toContainText(tr.Hardware.reportReasons.SPAM);
    await expect(item).toContainText(details);
    await shot(admin.page, "hw01-admin-vaka");
    await removeCase(item, "HARDWARE_REVIEW", "hw01-admin");

    await openProduct(reporter, product.id);
    await expect(reviewArticle(reporter.page, otherBody)).toHaveCount(1);
    await expect(reviewArticle(reporter.page, body)).toHaveCount(0);
    const after = (await reviewsOf(reporter, product.id)).summary;
    expect(after.ratedReviews).toBe(1);
    expect(Number(after.averageRating)).toBe(5);
    const section = reporter.page.locator("section#reviews");
    await expect(section).toContainText(tr.Hardware.reviews.ratingValue.replace("{rating, number}", "5"));
    await expect(section).toContainText("1 kişi tarafından değerlendirildi");
    await showReviews(reporter.page, "hw01-b-sonra");

    await owner.page.goto("/tr/profil");
    await owner.page.getByRole("tab", { name: tr.Profile.tabs.hardwareReviews }).click();
    const mine = owner.page.locator("li").filter({ hasText: body });
    await expect(mine).toContainText(tr.Hardware.reviews.hidden, { timeout: 30000 });
    await mine.scrollIntoViewIfNeeded();
    await shot(owner.page, "hw01-a-profil");

    await verifyRemovalNotification({
      type: "HARDWARE_REVIEW_REMOVED",
      subjectId: product.id,
      title: tr.Notification.hardwareReviewRemoved.title,
      body: tr.Notification.hardwareReviewRemoved.body.replace("{productName}", product.name),
      unreadBefore,
      targetPath: `/tr/donanimlar/${product.id}`,
      shotName: "hw01-a"
    });
    await expect(owner.page.getByRole("heading", { name: tr.Hardware.reviews.title })).toBeVisible({ timeout: 60000 });
    await showReviews(owner.page, "hw01-a-hedef");
  });

  test("HW-E2E-02 reddedilen rapor incelemeyi ve istatistiği değiştirmez, bildirim üretmez", async () => {
    const product = await freshProduct();
    const body = `${marker} HW02 sahibin incelemesi`;
    const review = await createReview(owner, product.id, body, 4);
    test.info().annotations.push({ type: "veri", description: `ürün ${product.id} inceleme ${review.id}` });
    const before = (await reviewsOf(reporter, product.id)).summary;
    expect(before.ratedReviews).toBe(1);

    await openProduct(reporter, product.id);
    const dialog = await submitReviewReport(reporter.page, body, `${marker} HW02 rapor ayrıntısı`);
    await expect(dialog.getByText(tr.Hardware.reviews.reportSaved)).toBeVisible();

    const item = await openCase(review.id);
    await expect(item).toContainText(body);
    await dismissCase(item, "hw02-admin");

    await openProduct(reporter, product.id);
    await expect(reviewArticle(reporter.page, body)).toHaveCount(1);
    expect((await reviewsOf(reporter, product.id)).summary).toEqual(before);
    await showReviews(reporter.page, "hw02-b-gorunur");

    await owner.page.waitForTimeout(20000);
    expect(await removalNotifications("HARDWARE_REVIEW_REMOVED", product.id)).toHaveLength(0);
    await loadAndCountUnread(owner.page, "/tr");
    const panel = await openBell(owner.page);
    await expect(panel.getByText(
      tr.Notification.hardwareReviewRemoved.body.replace("{productName}", product.name))).toHaveCount(0);
  });

  test("CAM-E2E-01 kaldırılan kampanya listeden ve doğrudan adresten düşer, sahibine bildirim gider", async () => {
    const title = `${marker} CAM01 kampanya`;
    const deal = await createDeal(title, `${marker} CAM01 kampanya açıklaması`);
    test.info().annotations.push({ type: "veri", description: `kampanya ${deal.id}` });

    await searchDeals(reporter.page, title);
    await expect(reporter.page.getByRole("heading", { name: title })).toBeVisible();
    const dialog = await submitDealReport(reporter.page, title, `${marker} CAM01 rapor ayrıntısı`);
    await expect(dialog.getByText(tr.Hardware.deals.report.done)).toBeVisible();
    await shot(reporter.page, "cam01-b-rapor");

    const unreadBefore = await loadAndCountUnread(owner.page, "/tr");

    const item = await openCase(deal.id);
    await expect(item).toHaveAttribute("data-case-target-type", "DEAL_POST");
    await expect(item).toHaveAttribute("data-case-status", "OPEN");
    await expect(item).toContainText(tr.AdminModeration.hardware.type.DEAL_POST);
    await expect(item).toContainText(title);
    await expect(item).toContainText(`${marker} CAM01 rapor ayrıntısı`);
    await shot(admin.page, "cam01-admin-vaka");
    await removeCase(item, "DEAL_POST", "cam01-admin");

    await searchDeals(reporter.page, title);
    await expect(reporter.page.getByText("Eşleşen kampanya yok")).toBeVisible({ timeout: 30000 });
    await expect(reporter.page.getByRole("heading", { name: title })).toHaveCount(0);
    await shot(reporter.page, "cam01-b-arama");
    const listed = reporter.page.waitForResponse(
      (response) => response.url().includes("/api/v1/hardware/deal-posts?") && response.ok());
    await reporter.page.goto("/tr/donanimlar/kampanyalar");
    await listed;
    // Kartlar çizilmeden "yok" denetimi boşa geçmesin.
    await expect(reporter.page.locator("article").first()).toBeVisible({ timeout: 30000 });
    await expect(reporter.page.getByRole("heading", { name: title })).toHaveCount(0);

    await reporter.page.goto(`/tr/donanimlar/kampanyalar/${deal.id}`);
    await expect(reporter.page.getByText("Gönderi bulunamadı")).toBeVisible({ timeout: 60000 });
    await expect(reporter.page.getByRole("heading", { name: title })).toHaveCount(0);
    expect((await api(reporter, "GET", `/api/v1/hardware/deal-posts/${deal.id}`)).status).toBe(404);
    await shot(reporter.page, "cam01-b-dogrudan");

    await verifyRemovalNotification({
      type: "DEAL_POST_REMOVED",
      subjectId: deal.id,
      title: tr.Notification.dealPostRemoved.title,
      body: tr.Notification.dealPostRemoved.body.replace("{dealTitle}", title),
      unreadBefore,
      targetPath: "/tr/donanimlar/kampanyalar",
      shotName: "cam01-a"
    });
    await expect(owner.page.getByRole("search")).toBeVisible({ timeout: 60000 });
    await shot(owner.page, "cam01-a-hedef");
  });

  test("CAM-E2E-02 reddedilen rapor kampanyayı değiştirmez, bildirim üretmez", async () => {
    const title = `${marker} CAM02 kampanya`;
    const body = `${marker} CAM02 kampanya açıklaması`;
    const deal = await createDeal(title, body);
    test.info().annotations.push({ type: "veri", description: `kampanya ${deal.id}` });

    await searchDeals(reporter.page, title);
    const dialog = await submitDealReport(reporter.page, title, `${marker} CAM02 rapor ayrıntısı`);
    await expect(dialog.getByText(tr.Hardware.deals.report.done)).toBeVisible();

    const item = await openCase(deal.id);
    await expect(item).toContainText(title);
    await dismissCase(item, "cam02-admin");

    await searchDeals(reporter.page, title);
    await expect(reporter.page.getByRole("heading", { name: title })).toBeVisible({ timeout: 30000 });
    await reporter.page.goto(`/tr/donanimlar/kampanyalar/${deal.id}`);
    await expect(reporter.page.getByRole("heading", { name: title })).toBeVisible({ timeout: 60000 });
    await expect(reporter.page.getByText(body)).toBeVisible();
    await shot(reporter.page, "cam02-b-gorunur");
    const current = await api<Deal>(reporter, "GET", `/api/v1/hardware/deal-posts/${deal.id}`);
    expect(current.status).toBe(200);
    expect(current.body).toMatchObject({ title, body });

    await owner.page.waitForTimeout(20000);
    expect(await removalNotifications("DEAL_POST_REMOVED", deal.id)).toHaveLength(0);
    await loadAndCountUnread(owner.page, "/tr");
    const panel = await openBell(owner.page);
    await expect(panel.getByText(tr.Notification.dealPostRemoved.body.replace("{dealTitle}", title))).toHaveCount(0);
  });

  test("COMMON-E2E-01 kendi içeriği, yinelenen rapor, yetki, tek bildirim ve gizlilik", async () => {
    const product = await freshProduct();
    const reviewBody = `${marker} COMMON sahibin incelemesi`;
    const review = await createReview(owner, product.id, reviewBody, 3);
    const title = `${marker} COMMON kampanya`;
    const deal = await createDeal(title, `${marker} COMMON kampanya açıklaması`);
    test.info().annotations.push({ type: "veri", description: `ürün ${product.id} inceleme ${review.id} kampanya ${deal.id}` });

    // A kendi içeriğini raporlayamaz: düğme yok, API 400.
    await openProduct(owner, product.id);
    await expect(reviewArticle(owner.page, reviewBody)).toContainText(tr.Hardware.reviews.yours);
    await expect(reviewArticle(owner.page, reviewBody)
      .getByRole("button", { name: tr.Hardware.reviews.report, exact: true })).toHaveCount(0);
    await showReviews(owner.page, "common-a-kendi-inceleme");
    expect((await api(owner, "POST", `/api/v1/hardware/reviews/${review.id}/reports`, { reason: "SPAM" })).status).toBe(400);

    await owner.page.goto(`/tr/donanimlar/kampanyalar/${deal.id}`);
    await expect(owner.page.getByRole("heading", { name: title })).toBeVisible({ timeout: 60000 });
    await expect(owner.page.getByRole("button", { name: tr.Hardware.deals.report.action, exact: true })).toHaveCount(0);
    await shot(owner.page, "common-a-kendi-kampanya");
    expect((await api(owner, "POST", `/api/v1/hardware/deal-posts/${deal.id}/reports`, { reason: "SPAM" })).status).toBe(400);

    // B aynı içeriği ikinci kez raporlayamaz.
    await openProduct(reporter, product.id);
    let dialog = await submitReviewReport(reporter.page, reviewBody, `${marker} COMMON ilk rapor`);
    await expect(dialog.getByText(tr.Hardware.reviews.reportSaved)).toBeVisible();
    await openProduct(reporter, product.id);
    dialog = await submitReviewReport(reporter.page, reviewBody, `${marker} COMMON ikinci rapor`);
    await expect(dialog.getByText(tr.Hardware.reviews.duplicateReportDescription)).toBeVisible();
    await shot(reporter.page, "common-b-yinelenen-inceleme");
    expect((await api(reporter, "POST", `/api/v1/hardware/reviews/${review.id}/reports`, { reason: "SPAM" })).status).toBe(409);

    await searchDeals(reporter.page, title);
    dialog = await submitDealReport(reporter.page, title, `${marker} COMMON ilk rapor`);
    await expect(dialog.getByText(tr.Hardware.deals.report.done)).toBeVisible();
    await searchDeals(reporter.page, title);
    dialog = await submitDealReport(reporter.page, title, `${marker} COMMON ikinci rapor`);
    await expect(dialog.getByText(tr.Hardware.deals.report.duplicateDescription)).toBeVisible();
    await shot(reporter.page, "common-b-yinelenen-kampanya");
    expect((await api(reporter, "POST", `/api/v1/hardware/deal-posts/${deal.id}/reports`, { reason: "SPAM" })).status).toBe(409);

    // Normal kullanıcı yönetici karar ucunu kullanamaz.
    let cases: CaseRow[] = [];
    await expect.poll(async () => {
      const response = await api<CaseRow[]>(admin, "GET", "/api/v1/admin/moderation/cases?page=0");
      cases = response.body.filter((row) => row.targetId === review.id || row.targetId === deal.id);
      return cases.length;
    }, { timeout: 60000 }).toBe(2);
    for (const row of cases) {
      const forbidden = await api(reporter, "POST", `/api/v1/admin/moderation/cases/${row.id}/actions`,
        { action: "HIDE", reason: `${marker} yetkisiz deneme` });
      expect(forbidden.status).toBe(403);
      expect(forbidden.text).not.toContain("CSRF");
    }
    expect((await api(reporter, "GET", "/api/v1/admin/moderation/cases?page=0")).status).toBe(403);
    // Yetkisiz deneme içeriği değiştirmedi; testin kendi vakaları kuyrukta açık bırakılmaz.
    for (const row of cases) {
      expect((await api(admin, "POST", `/api/v1/admin/moderation/cases/${row.id}/actions`,
        { action: "DISMISS", reason: `${marker} test temizliği` })).status).toBe(202);
    }

    // Kaldırılan her içerik için tek bildirim ve raporlayan kimliği sızmaz.
    expect(removed.map((entry) => entry.type), "tam koşuda HW-01 ve CAM-01 sonrası çalışır")
      .toEqual(["HARDWARE_REVIEW_REMOVED", "DEAL_POST_REMOVED"]);
    const me = await api<{ accountId: string }>(reporter, "GET", "/api/v1/auth/me");
    expect(me.status).toBe(200);
    const profile = await api<{ username: string }>(reporter, "GET", "/api/v1/user/me");
    expect(profile.status).toBe(200);
    const reporterEmail = process.env.LTZ_LIVE_USER_B_EMAIL as string;
    const secrets = [me.body.accountId, reporterEmail];

    const all = await notificationsOfOwner();
    for (const value of secrets) expect(all.text.toLowerCase()).not.toContain(value.toLowerCase());
    await loadAndCountUnread(owner.page, "/tr");
    const panel = await openBell(owner.page);
    for (const entry of removed) {
      const matches = all.items.filter((item) => item.type === entry.type && item.subjectId === entry.subjectId);
      expect(matches).toHaveLength(1);
      expect(matches[0].actorId).toBeNull();
      expect(JSON.stringify(matches[0])).not.toContain(`"${profile.body.username}"`);
      const rendered = panel.locator("li > button").filter({ hasText: entry.body });
      await expect(rendered).toHaveCount(1);
      const text = (await rendered.innerText()).toLowerCase();
      for (const value of secrets) expect(text).not.toContain(value.toLowerCase());
      expect(text).not.toMatch(new RegExp(`(^|\\s)@?${profile.body.username.toLowerCase()}($|\\s)`));
    }
    await shot(owner.page, "common-a-bildirimler");
  });

  test("RESTORE-E2E-01 kaldırılan inceleme geri yüklenir, yeniden görünür ve istatistiğe döner", async () => {
    const product = await freshProduct();
    const body = `${marker} RST01 sahibin incelemesi`;
    const review = await createReview(owner, product.id, body, 2);
    test.info().annotations.push({ type: "veri", description: `ürün ${product.id} inceleme ${review.id}` });
    const before = (await reviewsOf(reporter, product.id)).summary;
    expect(before.ratedReviews).toBe(1);

    await openProduct(reporter, product.id);
    const dialog = await submitReviewReport(reporter.page, body, `${marker} RST01 rapor ayrıntısı`);
    await expect(dialog.getByText(tr.Hardware.reviews.reportSaved)).toBeVisible();

    const item = await openCase(review.id);
    await expect(item).toContainText(body);
    await removeCase(item, "HARDWARE_REVIEW", "rst01-admin");
    await openProduct(reporter, product.id);
    await expect(reviewArticle(reporter.page, body)).toHaveCount(0);
    expect((await reviewsOf(reporter, product.id)).summary.ratedReviews).toBe(0);

    await restoreCase(item, "rst01-admin");
    await expect.poll(async () => (await reviewsOf(reporter, product.id)).items.some((entry) => entry.id === review.id),
      { timeout: 30000 }).toBe(true);
    await openProduct(reporter, product.id);
    await expect(reviewArticle(reporter.page, body)).toHaveCount(1);
    expect((await reviewsOf(reporter, product.id)).summary).toEqual(before);
    await showReviews(reporter.page, "rst01-b-geri-geldi");

    await owner.page.goto("/tr/profil");
    await owner.page.getByRole("tab", { name: tr.Profile.tabs.hardwareReviews }).click();
    const mine = owner.page.locator("li").filter({ hasText: body });
    await expect(mine).toBeVisible({ timeout: 30000 });
    await expect(mine).not.toContainText(tr.Hardware.reviews.hidden);
    await shot(owner.page, "rst01-a-profil");
  });

  test("RESTORE-E2E-02 kaldırılan kampanya geri yüklenir, listede ve doğrudan adreste yeniden görünür", async () => {
    const title = `${marker} RST02 kampanya`;
    const body = `${marker} RST02 kampanya açıklaması`;
    const deal = await createDeal(title, body);
    test.info().annotations.push({ type: "veri", description: `kampanya ${deal.id}` });

    await searchDeals(reporter.page, title);
    const dialog = await submitDealReport(reporter.page, title, `${marker} RST02 rapor ayrıntısı`);
    await expect(dialog.getByText(tr.Hardware.deals.report.done)).toBeVisible();

    const item = await openCase(deal.id);
    await expect(item).toContainText(title);
    await removeCase(item, "DEAL_POST", "rst02-admin");
    expect((await api(reporter, "GET", `/api/v1/hardware/deal-posts/${deal.id}`)).status).toBe(404);

    await restoreCase(item, "rst02-admin");
    await expect.poll(async () => (await api(reporter, "GET", `/api/v1/hardware/deal-posts/${deal.id}`)).status,
      { timeout: 30000 }).toBe(200);
    await searchDeals(reporter.page, title);
    await expect(reporter.page.getByRole("heading", { name: title })).toBeVisible({ timeout: 30000 });
    await reporter.page.goto(`/tr/donanimlar/kampanyalar/${deal.id}`);
    await expect(reporter.page.getByRole("heading", { name: title })).toBeVisible({ timeout: 60000 });
    await expect(reporter.page.getByText(body)).toBeVisible();
    await shot(reporter.page, "rst02-b-geri-geldi");
    const current = await api<Deal>(reporter, "GET", `/api/v1/hardware/deal-posts/${deal.id}`);
    expect(current.body).toMatchObject({ title, body });
  });
});
