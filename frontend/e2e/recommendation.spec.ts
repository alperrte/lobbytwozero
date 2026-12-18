import { expect, test, type Page } from "@playwright/test";
import { chooseOption } from "./fixtures/select";

// Tarayıcı sözleşme fixture'ları: Gateway yanıtları `docs/api.md` RECOMMENDATION sözleşmesine göre taklit edilir.
// Canlı backend yetkilendirmesini veya gerçek öneri kalitesini kanıtlamaz.
const accountId = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e66";
const runId = "0198a3c2-dddd-7d44-9a55-3f1c2b4d5e66";
const freshRunId = "0198a3c2-eeee-7d44-9a55-3f1c2b4d5e66";
const friendId = "0198a3c2-ffff-7d44-9a55-3f1c2b4d5e66";
const eventId = "0198a3c2-1111-7d44-9a55-3f1c2b4d5e66";
const gameA = "0198a3c2-2222-7d44-9a55-3f1c2b4d5e66";
const gameB = "0198a3c2-3333-7d44-9a55-3f1c2b4d5e66";
const now = "2026-11-20T10:00:00Z";

const titles: Record<string, string> = { [gameA]: "Kuzey Yolu", [gameB]: "Demir Liman" };
const item = (index: number, gameId: string) => ({ itemId: `0198a3c2-${index}${index}${index}${index}-7d44-9a55-3f1c2b4d5e66`, gameId, score: 90 - index, rank: index, reasonCode: "GENRE_RATING_AFFINITY", contribution: 90 - index, matchedGenres: ["rpg"] });
const run = (id: string, genre: string | null = null) => ({ runId: id, algorithmVersion: "rec-v1", createdAt: now, status: "PARTIAL", genre, platform: null, items: [item(1, gameA), item(2, gameB)], limitations: [] });
type Options = { consent?: boolean; friendsStatus?: number; emptyRuns?: boolean; emptyGeneration?: boolean; favoriteGenres?: string[] };
type Logged = { method: string; path: string; body: unknown; csrf: string | undefined };

async function installFixture(page: Page, options: Options = {}) {
  const baseURL = test.info().project.use.baseURL;
  if (!baseURL) throw new Error("Recommendation fixtures require a Playwright baseURL");
  const origin = new URL(baseURL).origin;
  await page.context().addCookies([{ name: "ltz_session", value: "1", url: origin }, { name: "XSRF-TOKEN", value: "test-csrf", url: origin }]);
  const requests: Logged[] = [];
  let consent = { recommendation: options.consent ?? true, version: 3 };
  await page.route("http://localhost:5080/api/v1/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname;
    const method = request.method();
    const headers = { "access-control-allow-origin": origin, "access-control-allow-credentials": "true", "access-control-allow-methods": "GET, POST, PUT, OPTIONS", "access-control-allow-headers": "content-type, accept, x-xsrf-token", "cache-control": "private, no-store" };
    const reply = (json: unknown, status = 200) => route.fulfill({ json, status, headers });
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers });
    const body = request.postData() ? JSON.parse(request.postData() as string) : null;
    requests.push({ method, path: path + url.search, body, csrf: request.headers()["x-xsrf-token"] });

    if (path === "/api/v1/auth/me") return reply({ accountId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" });
    if (path === "/api/v1/user/me") return reply({ userId: accountId, displayName: "Fixture player", username: "fixture", avatarUrl: null, favoriteGenres: options.favoriteGenres ?? ["rpg"] });
    if (path === "/api/v1/user/me/consents") {
      if (method === "PUT") consent = { recommendation: body.recommendation, version: consent.version + 1 };
      return reply({ ...consent, marketing: false });
    }
    if (!consent.recommendation && path.startsWith("/api/v1/recommendation/")) return reply({ type: "about:blank", title: "Forbidden", status: 403, code: "CONSENT_REQUIRED" }, 403);

    if (path === "/api/v1/recommendation/runs") return reply({ items: options.emptyRuns ? [] : [{ runId, algorithmVersion: "rec-v1", createdAt: now, resultCount: 2 }], nextCursor: null });
    if (path === `/api/v1/recommendation/runs/${runId}`) return reply(run(runId));
    if (path === `/api/v1/recommendation/runs/${freshRunId}`) return reply(run(freshRunId, "rpg"));
    const feedback = path.match(/^\/api\/v1\/recommendation\/runs\/[^/]+\/items\/([^/]+)\/feedback$/);
    if (feedback) return reply(method === "PUT" ? { itemId: feedback[1], value: body.feedback, version: body.version + 1 } : { itemId: feedback[1], value: null, version: 0 });
    if (path === "/api/v1/recommendation/games" && method === "POST") {
      const generated = run(freshRunId, body.genre ?? null);
      if (options.emptyGeneration) return reply({ ...generated, status: "EMPTY", items: [] });
      if (options.favoriteGenres?.length === 0) return reply({
        ...generated,
        items: generated.items.map((entry) => ({ ...entry, reasonCode: "CATALOG_DISCOVERY", matchedGenres: [] })),
        limitations: ["BOUNDED_CATALOG_DISCOVERY_50"]
      });
      return reply(generated);
    }
    if (path === "/api/v1/recommendation/friends") return options.friendsStatus ? reply({ type: "about:blank", title: "Unavailable", status: options.friendsStatus }, options.friendsStatus) : reply({ kind: "FRIEND_SUGGESTIONS", algorithmVersion: "rec-v1", createdAt: now, items: [{ userId: friendId, score: 5, sharedGenres: ["rpg"], sharedPlatforms: ["pc"], sharedPlayerTypes: [] }], limitations: [] });
    if (path === "/api/v1/recommendation/players") return reply({ kind: "SIMILAR_PLAYERS", algorithmVersion: "rec-v1", createdAt: now, items: [{ userId: friendId, score: 5, sharedGenres: ["rpg"], sharedPlatforms: [], sharedPlayerTypes: [] }], limitations: [] });
    if (path === "/api/v1/recommendation/assistant") return reply({ contractVersion: "assistant-v1", algorithmVersion: "rec-v1", topic: body.topic, intent: body.intent, locale: body.locale, status: "GUIDANCE", template: "history", message: "Geçmiş listelerin Öneri geçmişi ekranında.", steps: ["OPEN_RECOMMENDATION_HISTORY"], missingFields: [] });
    if (path === "/api/v1/recommendation/events") return reply({ algorithmVersion: "rec-v1", createdAt: now, items: [{ eventId, type: "TOURNAMENT", title: "Kış Kupası", startsAt: "2026-12-05T17:00:00Z", endsAt: "2026-12-05T20:00:00Z", gameId: gameA, score: 3, sharedGenres: ["rpg"], sharedPlatforms: [] }], limitations: [] });

    if (path === "/api/v1/game/terms") return reply({ items: url.searchParams.get("kind") === "GENRE" ? [{ code: "rpg", nameTr: "Rol yapma", nameEn: "Role-playing", gameCount: 2 }] : [{ code: "pc", nameTr: "PC", nameEn: "PC", gameCount: 2 }] });
    if (path === "/api/v1/game/games/batch") return reply({ items: body.gameIds.map((gameId: string) => ({ gameId, title: titles[gameId] ?? "Oyun", coverUrl: null, externalReferences: [] })) });
    if (path === "/api/v1/game/games/recommendation-metadata/batch") return reply({ items: body.gameIds.map((gameId: string) => ({ gameId, genres: [{ code: "rpg" }], platforms: [{ code: "pc" }], systemRequirements: [{ platform: "windows" }] })) });
    if (path === "/api/v1/user/profiles/batch") return reply({ items: [{ userId: friendId, username: "deniz", displayName: "Deniz", avatar: null }] });
    if (path === "/api/v1/social/friend-requests") return reply({ id: "r-1" }, 201);
    if (path === `/api/v1/event/events/${eventId}/participations`) return reply({ id: "p-1", eventId, status: "JOINED" }, 201);
    return reply({}, 404);
  });
  return requests;
}

/** "Yeni öneri oluştur" penceresini açar; açmak istek göndermez. */
async function openGenerateDialog(page: Page) {
  await page.getByRole("main").getByRole("button", { name: "Yeni öneri oluştur" }).click();
  const dialog = page.getByRole("dialog", { name: "Yeni öneri oluştur" });
  await expect(dialog).toBeVisible();
  return dialog;
}

const generationPosts = (requests: Logged[]) => requests.filter((entry) => entry.method === "POST" && entry.path === "/api/v1/recommendation/games");

test("kullanıcı menüsü Sana Özel'i açar (kenar çubuğunda yok); açılışta öneri üretilmez", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  const requests = await installFixture(page);
  await page.goto("/tr");
  await expect(page.getByRole("navigation", { name: "Ana gezinme" }).getByRole("link", { name: "Sana Özel", exact: true })).toHaveCount(0);
  await page.getByRole("button", { name: /Fixture player/ }).first().click();
  const menu = page.getByRole("menu");
  expect((await menu.getByRole("menuitem").allTextContents()).map((text) => text.trim())).toEqual(["Profilim", "Arkadaşlarım", "Bilgisayarlarım", "Sana Özel", "Hesap ayarları", "Çıkış yap"]);
  await menu.getByRole("menuitem", { name: "Sana Özel", exact: true }).click();
  await expect(page).toHaveURL(/\/tr\/sana-ozel$/);
  const main = page.getByRole("main");
  await expect(main.getByRole("heading", { level: 1, name: "Sana Özel" })).toBeVisible();
  await expect(main.getByRole("link", { name: "Kuzey Yolu" }).first()).toBeVisible();
  await expect(main.getByText("Deniz").first()).toBeVisible();
  await expect(main.getByText("Kış Kupası")).toBeVisible();
  expect(generationPosts(requests)).toHaveLength(0);
  expect(await main.textContent()).not.toMatch(/\d+\s?%/);
});

test("oyun önerisi: filtreyle oluştur, beğen (CSRF) ve geçmişte aç", async ({ page }) => {
  const requests = await installFixture(page);
  await page.goto("/tr/sana-ozel/oyunlar");
  const main = page.getByRole("main");
  await expect(main.getByRole("heading", { name: "Son önerilerin" })).toBeVisible();
  expect(generationPosts(requests)).toHaveLength(0);

  const dialog = await openGenerateDialog(page);
  await chooseOption(dialog.getByRole("combobox", { name: "Tür" }), "rpg");
  await dialog.getByRole("button", { name: "Oluştur", exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await expect(main.getByRole("region", { name: "Yeni önerilerin" })).toBeFocused();
  const [post] = generationPosts(requests);
  expect(post?.body).toMatchObject({ genre: "rpg" });
  expect(post?.csrf).toBe("test-csrf");

  const like = main.getByRole("group", { name: "Kuzey Yolu için geri bildirim" }).getByRole("button", { name: "Beğendim" });
  await like.click();
  await expect(like).toHaveAttribute("aria-pressed", "true");
  const put = requests.find((entry) => entry.method === "PUT" && entry.path.endsWith("/feedback"));
  expect(put?.body).toMatchObject({ feedback: "LIKE" });
  expect(put?.csrf).toBe("test-csrf");

  await page.goto("/tr/sana-ozel/gecmis");
  await main.getByRole("link", { name: /Aç/ }).first().click();
  await expect(page).toHaveURL(new RegExp(`/tr/sana-ozel/gecmis/${runId}$`));
  await expect(main.getByRole("link", { name: "Demir Liman" }).first()).toBeVisible();
});

test("oyun önerisi: filtresiz istek boş döndüğünde oyun tercihlerine yönlendirir", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 650 });
  const requests = await installFixture(page, { emptyRuns: true, emptyGeneration: true });
  await page.goto("/tr/sana-ozel/oyunlar");
  const main = page.getByRole("main");

  const dialog = await openGenerateDialog(page);
  await dialog.getByRole("button", { name: "Oluştur", exact: true }).click();

  const results = main.getByRole("region", { name: "Yeni önerilerin" });
  await expect(results).toBeFocused();
  await expect(results.getByRole("heading", { name: "Bu listede oyun yok" })).toBeInViewport();
  expect(generationPosts(requests).map((entry) => entry.body)).toEqual([{ size: 12 }]);

  await results.getByRole("link", { name: "Profili düzenle" }).click();
  await expect(page).toHaveURL("/tr/profil/duzenle");
  await main.getByRole("link", { name: "Oyun tercihleri" }).click();
  await expect(page).toHaveURL("/tr/profil/duzenle#oyun-tercihleri");
  await expect(main.getByRole("heading", { name: "Oyun tercihleri" })).toBeInViewport();
});

test("oyun önerisi: favori tür yoksa tüm kategorilerden katalog kartları oluşturur", async ({ page }) => {
  const options: Options = { emptyRuns: true, favoriteGenres: [] };
  const requests = await installFixture(page, options);
  const gamesUrl = "/tr/sana-ozel/oyunlar";
  await page.goto(gamesUrl);
  const main = page.getByRole("main");
  const dialog = await openGenerateDialog(page);
  const generate = dialog.getByRole("button", { name: "Oluştur", exact: true });

  await expect(dialog.getByText(/Henüz favori oyun türü seçmedin/)).toBeVisible();
  await expect(generate).toBeEnabled();
  await generate.click();
  const results = main.getByRole("region", { name: "Yeni önerilerin" });
  await expect(results.getByRole("link", { name: "Kuzey Yolu" })).toBeVisible();
  await expect(results.getByText("Katalogdaki popülerlik sırasına göre seçildi.")).toHaveCount(2);
  expect(generationPosts(requests).map((entry) => entry.body)).toEqual([{ size: 12 }]);
});

test("geçmiş boşsa dürüst boş durum gösterilir", async ({ page }) => {
  await installFixture(page, { emptyRuns: true });
  await page.goto("/tr/sana-ozel/oyunlar");
  await expect(page.getByRole("main").getByText("Henüz öneri oluşturmadın")).toBeVisible();
});

for (const [closedPath, homePath, gamesPath] of [
  ["/tr/sana-ozel/donanim", "/tr/sana-ozel", "/tr/sana-ozel/oyunlar"],
  ["/en/for-you/hardware", "/en/for-you", "/en/for-you/games"]
]) {
  test(`kapalı donanım önerisi ${closedPath} adresinden Sana Özel'e yönlendirir`, async ({ page }) => {
    const requests = await installFixture(page);
    await page.goto(closedPath);
    await expect(page).toHaveURL(homePath);
    await expect(page.locator('meta[name="robots"][content*="noindex"][content*="nofollow"]')).toHaveCount(1);
    const main = page.getByRole("main");
    await expect(main.locator(`a[href="${closedPath}"]`)).toHaveCount(0);
    await expect(main.locator(`a[href="${gamesPath}"]`).first()).toBeVisible();
    expect(requests.some((entry) => entry.path.startsWith("/api/v1/recommendation/games/hardware-compatible"))).toBe(false);
  });
}

test("arkadaş önerisi ve etkinlik katılımı gerçek uçlara gider", async ({ page }) => {
  const requests = await installFixture(page);
  await page.goto("/tr/sana-ozel/arkadaslar");
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Deniz kişisini arkadaş olarak ekle" }).click();
  await expect(main.getByRole("status").filter({ hasText: "İstek gönderildi" })).toBeVisible();
  expect(requests.find((entry) => entry.path === "/api/v1/social/friend-requests")?.body).toEqual({ receiverId: friendId });

  await page.goto("/tr/sana-ozel/etkinlikler");
  await main.getByRole("button", { name: "Kış Kupası etkinliğine katıl" }).click();
  await expect(main.getByRole("status").filter({ hasText: "Katıldın" })).toBeVisible();
  expect(requests.some((entry) => entry.method === "POST" && entry.path === `/api/v1/event/events/${eventId}/participations`)).toBe(true);
});

test("rıza yoksa kapı gösterilir; 'İzin ver' gerçek PUT atar", async ({ page }) => {
  const requests = await installFixture(page, { consent: false });
  await page.goto("/tr/sana-ozel");
  const main = page.getByRole("main");
  await expect(main.getByRole("heading", { name: "Kişisel öneriler için izin gerekiyor" })).toBeVisible();
  expect(requests.some((entry) => entry.path.startsWith("/api/v1/recommendation/"))).toBe(false);
  await main.getByRole("button", { name: "İzin ver" }).click();
  await expect(main.getByRole("heading", { name: "Kişisel öneriler için izin gerekiyor" })).toHaveCount(0);
  const put = requests.find((entry) => entry.method === "PUT" && entry.path === "/api/v1/user/me/consents");
  expect(put?.body).toEqual({ version: 3, recommendation: true });
  expect(put?.csrf).toBe("test-csrf");
});

test("bir bölüm düşerse yalnız o bölüm hata gösterir", async ({ page }) => {
  await installFixture(page, { friendsStatus: 503 });
  await page.goto("/tr/sana-ozel");
  const main = page.getByRole("main");
  await expect(main.getByRole("alert").first()).toBeVisible();
  await expect(main.getByText("Kış Kupası")).toBeVisible();
  await expect(main.getByRole("link", { name: "Kuzey Yolu" }).first()).toBeVisible();
});

test("oyun önerisi penceresi: açmak istek atmaz, Escape kapatır ve odak düğmeye döner", async ({ page }) => {
  const requests = await installFixture(page);
  await page.goto("/tr/sana-ozel/oyunlar");
  const opener = page.getByRole("main").getByRole("button", { name: "Yeni öneri oluştur" });
  await opener.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("dialog", { name: "Yeni öneri oluştur" })).toBeVisible();
  expect(generationPosts(requests)).toHaveLength(0);
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(opener).toBeFocused();
  expect(generationPosts(requests)).toHaveLength(0);
});

test("320px: oyun önerisi penceresi, filtre paneli ve LTZ Rehber yatay taşma yapmaz", async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await installFixture(page);
  const fits = () => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
  await page.goto("/tr/sana-ozel/oyunlar");
  // Dar kartta geri bildirim düğmeleri metni kesmez ("Beğend…" regresyonu); sığmazsa alt satıra geçer.
  const feedback = page.getByRole("group", { name: /için geri bildirim$/ }).first().getByRole("button");
  await expect(feedback).toHaveCount(2);
  expect(await feedback.evaluateAll((buttons) => buttons.every((button) => [button, button.lastElementChild as HTMLElement].every((el) => el.scrollWidth <= el.clientWidth)))).toBe(true);
  const dialog = await openGenerateDialog(page);
  const box = await dialog.boundingBox();
  expect(box && box.x >= 0 && box.x + box.width <= 320).toBe(true);
  expect(await fits()).toBe(true);
  await page.keyboard.press("Escape");
  await page.goto("/tr/sana-ozel/oyuncular");
  await page.getByRole("main").getByRole("button", { name: "Filtreler" }).click();
  await expect(page.getByRole("main").getByRole("combobox", { name: "Platform" })).toBeVisible();
  expect(await fits()).toBe(true);
  await page.getByRole("button", { name: "LTZ Rehber" }).first().click();
  await expect(page.getByRole("dialog", { name: "LTZ Rehber" })).toBeVisible();
  expect(await fits()).toBe(true);
});

test("benzer oyuncular: filtreler düğmeyle açılan panelde, arama kutusu yok", async ({ page }) => {
  await installFixture(page);
  await page.goto("/tr/sana-ozel/oyuncular");
  const main = page.getByRole("main");
  const toggle = main.getByRole("button", { name: "Filtreler" });
  await expect(toggle).toHaveAttribute("aria-expanded", "false");
  await expect(main.getByRole("searchbox")).toHaveCount(0);
  await toggle.click();
  await expect(toggle).toHaveAttribute("aria-expanded", "true");
  await expect(main.getByRole("combobox", { name: "Tür" })).toBeVisible();
  await expect(main.getByRole("combobox", { name: "Platform" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(toggle).toHaveAttribute("aria-expanded", "false");
  await expect(toggle).toBeFocused();
});

test("LTZ Rehber: kuralla çalışan akış sabit sözleşmeyle istek atar ve geçmişe götürür", async ({ page }) => {
  const requests = await installFixture(page);
  await page.goto("/tr/sana-ozel");
  const opener = page.getByRole("button", { name: "LTZ Rehber" }).first();
  await opener.click();
  const dialog = page.getByRole("dialog", { name: "LTZ Rehber" });
  await expect(dialog).toBeVisible();
  await expect(dialog.getByRole("textbox")).toHaveCount(0);
  await dialog.getByText("Eski önerilerimi görmek istiyorum", { exact: true }).click();
  await expect(dialog.getByRole("radio", { name: /Eski önerilerimi görmek istiyorum/ })).toBeChecked();
  await dialog.getByRole("button", { name: "Yol göster" }).click();
  await expect(dialog.getByText("Geçmiş listelerin Öneri geçmişi ekranında.")).toBeVisible();
  const post = requests.find((entry) => entry.method === "POST" && entry.path === "/api/v1/recommendation/assistant");
  expect(post?.body).toEqual({ contractVersion: "assistant-v1", topic: "LTZ_USAGE", intent: "VIEW_HISTORY", locale: "tr" });
  await dialog.getByRole("link").first().click();
  await expect(page).toHaveURL(/\/tr\/sana-ozel\/gecmis$/);
});

test("LTZ Rehber: Escape paneli kapatır ve odak açan düğmeye döner", async ({ page }) => {
  await installFixture(page);
  await page.goto("/tr/sana-ozel");
  const opener = page.getByRole("button", { name: "LTZ Rehber" }).first();
  await opener.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("dialog", { name: "LTZ Rehber" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(opener).toBeFocused();
});

for (const viewport of [{ width: 375, height: 812 }, { width: 768, height: 1024 }, { width: 1440, height: 1000 }]) {
  for (const scheme of ["light", "dark"] as const) {
    test(`hub ${viewport.width}px ${scheme}: taşma yok (tr + en)`, async ({ page }) => {
      await page.setViewportSize(viewport);
      await page.emulateMedia({ colorScheme: scheme });
      await installFixture(page);
      for (const [locale, path, heading] of [["tr", "/tr/sana-ozel", "Sana Özel"], ["en", "/en/for-you", "For You"]] as const) {
        await page.goto(path);
        await expect(page.getByRole("main").getByRole("heading", { level: 1, name: heading })).toBeVisible();
        await expect(page.getByRole("main").getByText("Kış Kupası")).toBeVisible();
        await expect(page.locator("html")).toHaveAttribute("lang", locale);
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
        await page.screenshot({ path: `test-results/playwright/recommendation-${locale}-${viewport.width}-${scheme}.png`, fullPage: true });
      }
    });
  }
}
