import { expect, test, type BrowserContext, type Page } from "@playwright/test";
import { installAuthorCards } from "./fixtures/author-cards";
import { chooseOption } from "./fixtures/select";

// Browser contract fixtures with ONE in-memory fake backend shared by two separate browser contexts (two accounts).
// This proves the UI flow and the request contract; it does not prove live backend authorization or similarity ranking.
const gameId = "0198a3c2-cccc-7d44-9a55-3f1c2b4d5e66";
const accounts = {
  one: { accountId: "0198a3c2-1111-7d44-9a55-3f1c2b4d5e66", profileId: "0198a3c2-a111-7d44-9a55-3f1c2b4d5e66", token: "csrf-one" },
  two: { accountId: "0198a3c2-2222-7d44-9a55-3f1c2b4d5e66", profileId: "0198a3c2-a222-7d44-9a55-3f1c2b4d5e66", token: "csrf-two" }
} as const;
type Who = keyof typeof accounts;
const hardware = { cpuName: "Ryzen 5 7600", gpuName: "GeForce RTX 4060", ramGb: 32 };
// Yalnız test: yazar kartı sahte User toplu uç yanıtından gelir (gerçek kullanıcı verisi değildir).
const authorCards = [{ userId: accounts.one.accountId, username: "fixture_one", displayName: "Fixture Oyuncu Bir" }];

type Stored = { id: string; owner: Who; requestId: string; values: { resolution: string; graphicsPreset: string; avgFps: number; note?: string }; published: boolean; version: number };

function createBackend() {
  const store: Stored[] = [];
  const publishBodies: Array<Record<string, unknown>> = [];
  const sharedUrls: string[] = [];
  return { store, publishBodies, sharedUrls };
}
type Backend = ReturnType<typeof createBackend>;

async function install(context: BrowserContext, page: Page, who: Who, backend: Backend, options: { failFirstPublish?: boolean; computersUnavailable?: boolean; computerPages?: number } = {}) {
  const baseURL = test.info().project.use.baseURL;
  if (!baseURL) throw new Error("Fixtures require a Playwright baseURL");
  const origin = new URL(baseURL).origin;
  const me = accounts[who];
  await context.addCookies([{ name: "ltz_session", value: "1", url: origin }, { name: "XSRF-TOKEN", value: me.token, url: origin }]);
  let failed = false;
  await page.route("http://localhost:5080/api/v1/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname;
    const headers = { "access-control-allow-origin": origin, "access-control-allow-credentials": "true", "access-control-allow-methods": "GET, POST, PUT, DELETE, OPTIONS", "access-control-allow-headers": "content-type, accept, x-xsrf-token", "cache-control": "private, no-store" };
    const reply = (json: unknown, status = 200) => route.fulfill({ json, status, headers });
    if (request.method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    const card = (item: Stored, asMine: boolean) => ({
      id: item.id, authorId: accounts[item.owner].accountId, gameId, gameTitle: "Fixture Game", hardware, resolution: item.values.resolution, graphicsPreset: item.values.graphicsPreset,
      avgFps: item.values.avgFps, note: item.values.note ?? null, publishedAt: "2026-11-02T10:00:00Z",
      mine: asMine
    });
    if (path === "/api/v1/auth/me") return reply({ accountId: me.accountId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" });
    if (path === "/api/v1/user/me") return reply({ userId: me.accountId, displayName: `Player ${who}`, username: who, avatarUrl: null });
    if (path === "/api/v1/performance/devices") return reply([]);
    if (path === "/api/v1/performance/sync-consent") return reply({ granted: false, grantedAt: null, revokedAt: null });
    if (path === "/api/v1/performance/sessions") return reply({ items: [], page: 0, size: 20, hasNext: false, totalElements: 0 });
    if (path === "/api/v1/hardware/profiles") {
      if (options.computersUnavailable) return reply({ code: "DEPENDENCY_UNAVAILABLE" }, 503);
      const index = Number(url.searchParams.get("page") ?? 0);
      const totalPages = options.computerPages ?? 1;
      const computer = { id: index === 0 ? me.profileId : crypto.randomUUID(), name: index === 0 ? "Fixture computer" : `Fixture computer page ${index + 1}`, deviceType: "DESKTOP", caseColor: "BLACK", source: "MANUAL", version: 0, createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-01T10:00:00Z" };
      return reply({ items: [computer], page: index, size: 12, totalElements: totalPages, totalPages });
    }
    if (path === "/api/v1/game/games/search") return reply({ items: [{ game: { gameId, title: "Fixture Game" } }] });
    if (path === "/api/v1/performance/experiences/preview") return reply({ hardware, publishable: true });
    if (path === "/api/v1/performance/experiences/mine") return reply(backend.store.filter((item) => item.owner === who).map((item) => ({
      ...card(item, true), hardwareProfileId: me.profileId, status: item.published ? "PUBLISHED" : "UNPUBLISHED", consentedAt: "2026-11-02T10:00:00Z",
      createdAt: "2026-11-02T10:00:00Z", updatedAt: "2026-11-02T10:00:00Z", version: item.version
    })));
    if (path === "/api/v1/performance/experiences" && request.method() === "GET") {
      backend.sharedUrls.push(path + url.search);
      const items = backend.store.filter((item) => item.published && item.owner !== who).map((item) => card(item, false));
      return reply({ items, page: 0, size: 10, hasNext: false, totalElements: items.length });
    }
    if (path === "/api/v1/performance/experiences" && request.method() === "POST") {
      expect(request.headers()["x-xsrf-token"]).toBe(me.token);
      const body = request.postDataJSON() as Record<string, unknown>;
      backend.publishBodies.push(body);
      if (options.failFirstPublish && !failed) { failed = true; return reply({ code: "DEPENDENCY_UNAVAILABLE" }, 503); }
      const existing = backend.store.find((item) => item.requestId === body.clientRequestId);
      if (existing) return reply(card(existing, true), 200);
      const created: Stored = { id: crypto.randomUUID(), owner: who, requestId: String(body.clientRequestId), values: { resolution: String(body.resolution), graphicsPreset: String(body.graphicsPreset), avgFps: Number(body.avgFps), ...(body.note ? { note: String(body.note) } : {}) }, published: true, version: 0 };
      backend.store.push(created);
      return reply(card(created, true), 201);
    }
    const unpublish = path.match(/^\/api\/v1\/performance\/experiences\/([^/]+)\/unpublish$/);
    if (unpublish && request.method() === "POST") {
      expect(request.headers()["x-xsrf-token"]).toBe(me.token);
      const found = backend.store.find((item) => item.id === unpublish[1] && item.owner === who);
      if (!found) return reply({ code: "NOT_FOUND" }, 404);
      found.published = false; found.version += 1;
      return reply(card(found, true));
    }
    const republish = path.match(/^\/api\/v1\/performance\/experiences\/([^/]+)\/publish$/);
    if (republish && request.method() === "POST") {
      expect(request.headers()["x-xsrf-token"]).toBe(me.token);
      expect(request.postDataJSON()).toEqual({ consent: true });
      const found = backend.store.find((item) => item.id === republish[1] && item.owner === who);
      if (!found) return reply({ code: "NOT_FOUND" }, 404);
      found.published = true; found.version += 1;
      return reply(card(found, true));
    }
    return reply({}, 404);
  });
}

async function fillShareForm(page: Page, who: Who) {
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Deneyim paylaş", exact: true }).click();
  const form = main.locator("form");
  await form.getByRole("searchbox").fill("Fixture");
  await form.getByRole("button", { name: "Fixture Game", exact: true }).click();
  await expect(form.getByTestId("selected-game")).toHaveText("Fixture Game");
  await chooseOption(form.locator("#share-computer"), accounts[who].profileId);
  await expect(form.getByText("GeForce RTX 4060")).toBeVisible();
  await form.getByLabel("Çözünürlük").fill("1920x1080");
  await chooseOption(form.locator("#share-preset"), "HIGH");
  await form.getByLabel("Ortalama FPS").fill("87,5");
  await form.getByLabel("Kısa not (isteğe bağlı)").fill("Akıcı çalıştı");
  return form;
}

test("two accounts: one publishes, the other finds a similar-system report, unpublish removes it", async ({ browser }) => {
  const backend = createBackend();
  const contextOne = await browser.newContext({ baseURL: test.info().project.use.baseURL });
  const contextTwo = await browser.newContext({ baseURL: test.info().project.use.baseURL });
  const pageOne = await contextOne.newPage();
  const pageTwo = await contextTwo.newPage();
  await install(contextOne, pageOne, "one", backend);
  await install(contextTwo, pageTwo, "two", backend);
  // Yazar kartları yalnız ikinci hesapta (okuyucu) gerekir; fikstür CSRF çerezi birinci hesabın jeton doğrulamasını bozmasın diye orada kurulmaz.
  await installAuthorCards(pageTwo, authorCards);

  // Account 1 publishes: explicit consent is required.
  await pageOne.goto("/tr/performans/panel");
  const form = await fillShareForm(pageOne, "one");
  const publish = form.getByRole("button", { name: "Yayımla", exact: true });
  await expect(publish).toBeDisabled();
  await form.getByRole("checkbox").check();
  const computer = form.locator("#share-computer");
  await chooseOption(computer, { index: 0 });
  await chooseOption(computer, accounts.one.profileId);
  await expect(form.getByRole("checkbox")).not.toBeChecked();
  await expect(publish).toBeDisabled();
  await form.getByRole("checkbox").check();
  await publish.click();
  await expect(pageOne.getByRole("status").filter({ hasText: "Deneyimin yayımlandı." })).toBeVisible();
  expect(backend.publishBodies).toHaveLength(1);
  expect(backend.publishBodies[0]).toMatchObject({ gameId, hardwareProfileId: accounts.one.profileId, resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 87.5, note: "Akıcı çalıştı", consent: true });
  // Own shares are managed from the profile, not from the performance page.
  await expect(pageOne.getByRole("region", { name: "Performans Değerlendirmelerim" })).toHaveCount(0);
  await pageOne.getByRole("link", { name: /profilindeki Performans Değerlendirmelerim sekmesinden/ }).click();
  await pageOne.getByRole("tab", { name: "Performans Değerlendirmelerim", exact: true }).click();
  const mine = pageOne.getByRole("region", { name: "Performans Değerlendirmelerim" });
  await expect(mine.getByTestId("my-experience")).toContainText("Yayında");

  // Account 2 opens the feed: no computer filter exists, all shared experiences are listed with their author.
  await pageTwo.goto("/tr/performans/panel");
  const discovery = pageTwo.getByRole("region", { name: "Paylaşılan performans deneyimleri" });
  await expect(discovery.getByRole("combobox", { name: "Bilgisayarım" })).toHaveCount(0);
  const cards = discovery.getByTestId("experience-card");
  await expect(cards).toHaveCount(1);
  await expect(cards.first()).toContainText("Fixture Game");
  await expect(cards.first()).toContainText("Fixture Oyuncu Bir");
  await expect(cards.first()).not.toContainText("Aynı ekran kartı");
  await expect(cards.first()).toContainText("87.5 FPS");
  await expect(cards.first()).toContainText("1920x1080");
  await expect(cards.first()).toContainText("Oyuncu beyanı");
  await expect(cards.first()).toContainText("Akıcı çalıştı");
  expect(backend.sharedUrls.length).toBeGreaterThan(0);
  expect(backend.sharedUrls.some((entry) => entry.includes("hardwareProfileId="))).toBe(false);
  // Yazar yalnız oyuncu profiline bağlanır; bilgisayar kimliği ve adı kartta yer almaz.
  await expect(cards.first().getByRole("link", { name: /Fixture Oyuncu Bir/ })).toHaveAttribute("href", new RegExp(`/tr/oyuncular/${accounts.one.accountId}$`));
  const html = await cards.first().innerHTML();
  expect(html).not.toContain(accounts.one.profileId);
  expect(html).not.toContain("Fixture computer");

  await expect(discovery.getByRole("checkbox", { name: "Yalnız benzer sistemler" })).toHaveCount(0);
  await discovery.getByRole("searchbox").fill("Fixture");
  await discovery.getByRole("button", { name: "Fixture Game", exact: true }).click();
  await expect(cards).toHaveCount(1);
  expect(backend.sharedUrls.some((entry) => entry.includes(`gameId=${gameId}`))).toBe(true);
  expect(backend.sharedUrls.some((entry) => entry.includes("similarOnly="))).toBe(false);

  // Account 1 unpublishes; account 2 no longer sees it after reloading.
  await mine.getByRole("button", { name: "Yayından kaldır" }).click();
  await expect(mine.getByTestId("my-experience")).toContainText("Yayında değil");
  await pageTwo.reload();
  const again = pageTwo.getByRole("region", { name: "Paylaşılan performans deneyimleri" });
  await expect(again.getByText("Henüz paylaşılmış deneyim yok")).toBeVisible();
  await expect(again.getByTestId("experience-card")).toHaveCount(0);

  await mine.getByRole("button", { name: "Yeniden yayımla" }).click();
  await pageOne.getByRole("dialog").getByRole("button", { name: "Vazgeç" }).click();
  await expect(mine.getByTestId("my-experience")).toContainText("Yayında değil");
  await mine.getByRole("button", { name: "Yeniden yayımla" }).click();
  await pageOne.getByRole("dialog").getByRole("button", { name: "Yeniden yayımla" }).click();
  await expect(mine.getByTestId("my-experience").getByText("Yayında", { exact: true })).toBeVisible();
  await pageTwo.reload();
  await expect(again.getByTestId("experience-card")).toHaveCount(1);

  await contextOne.close();
  await contextTwo.close();
});

test("a failed publish can be retried with the same request id so no duplicate is created", async ({ page, context }) => {
  const backend = createBackend();
  await install(context, page, "one", backend, { failFirstPublish: true });
  await page.goto("/tr/performans/panel");
  const form = await fillShareForm(page, "one");
  await form.getByRole("checkbox").check();
  await form.getByRole("button", { name: "Yayımla", exact: true }).click();
  await expect(form.getByRole("alert")).toContainText("Bağımlı servis");
  expect(backend.store).toHaveLength(0);
  await form.getByRole("button", { name: "Yayımla", exact: true }).click();
  await expect(page.getByRole("status").filter({ hasText: "Deneyimin yayımlandı." })).toBeVisible();
  expect(backend.publishBodies).toHaveLength(2);
  expect(backend.publishBodies[1].clientRequestId).toBe(backend.publishBodies[0].clientRequestId);
  expect(backend.store).toHaveLength(1);
});

test("mobile: share form and discovery fit without horizontal scroll", async ({ page, context }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  const backend = createBackend();
  await install(context, page, "one", backend);
  await page.goto("/tr/performans/panel");
  await expect(page.getByRole("combobox", { name: "Bilgisayarım" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Filtreler", exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await fillShareForm(page, "one");
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.screenshot({ path: "test-results/playwright/performance-experiences-375.png", fullPage: true });
});

test("hardware failure can be retried and computers past the third page can be chosen", async ({ page, context }) => {
  const hardware = { computersUnavailable: true, computerPages: 4 };
  await install(context, page, "one", createBackend(), hardware);
  await page.goto("/tr/performans/panel");
  const main = page.getByRole("main");
  // Bilgisayarlar yalnız paylaşım formu açıkken yüklenir; akışta donanım isteği yoktur.
  await expect(main.getByRole("alert")).toHaveCount(0);
  await main.getByRole("button", { name: "Deneyim paylaş", exact: true }).click();
  const error = main.getByRole("alert");
  await expect(error).toContainText("Bağımlı servis");
  await expect(main.getByText("Kayıtlı bilgisayarın yok.")).toHaveCount(0);
  hardware.computersUnavailable = false;
  await error.getByRole("button").click();
  const computer = main.locator("#share-computer");
  await computer.click();
  await page.getByRole("option", { name: "Fixture computer page 4" }).click();
  await expect(computer).toHaveText("Fixture computer page 4");
});

// WCAG 1.4.10: 320 CSS px genişlikte Performans akışı ve paylaşım formu yatay kaydırma olmadan yeniden akar.
test.describe("320px yeniden akış", () => {
  test.use({ viewport: { width: 320, height: 800 } });
  const overflow = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - innerWidth);

  test("akış kartları, filtre paneli ve paylaşım formu yatay taşmaz", async ({ page, context }) => {
    const backend = createBackend();
    // Fikstür: başka bir hesabın yayımlanmış deneyimi akışta yazar satırıyla görünür.
    backend.store.push({ id: crypto.randomUUID(), owner: "one", requestId: "fixture-request", values: { resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 87.5, note: "Fixture not" }, published: true, version: 0 });
    await install(context, page, "two", backend);
    // Uzun görünen ad ve kullanıcı adı yazar satırında kısaltılır; kartı 320px'in dışına itmez.
    await installAuthorCards(page, [{ userId: accounts.one.accountId, username: "fixture_long_username_example", displayName: "Fixture Oyuncu Çok Uzun Görünen Adı Örneği" }]);
    await page.goto("/tr/performans/panel");
    await expect(page.getByTestId("experience-card")).toHaveCount(1);
    await expect(page.getByTestId("experience-card")).toContainText("Fixture Oyuncu Çok Uzun Görünen Adı Örneği");
    expect(await overflow(page)).toBeLessThanOrEqual(0);
    await page.getByRole("button", { name: "Filtreler", exact: true }).click();
    await expect(page.locator("#discover-resolution")).toBeVisible();
    expect(await overflow(page)).toBeLessThanOrEqual(0);
    await fillShareForm(page, "two");
    expect(await overflow(page)).toBeLessThanOrEqual(0);
  });
});
