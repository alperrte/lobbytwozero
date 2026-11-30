import { expect, test, type Page } from "@playwright/test";

// Browser contract fixtures only. These do not prove live backend authorization.
const accountId = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e66";
const sessionId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const startedAt = "2026-11-01T10:00:00Z";
const endedAt = "2026-11-01T11:00:00Z";

async function installFixture(page: Page, options: { guest?: boolean; empty?: boolean; historyStatus?: number; seriesStatus?: number; deleteStatus?: number } = {}) {
  const baseURL = test.info().project.use.baseURL;
  if (!baseURL) throw new Error("Performance fixtures require a Playwright baseURL");
  const origin = new URL(baseURL).origin;
  if (!options.guest) await page.context().addCookies([{ name: "ltz_session", value: "1", url: origin }, { name: "XSRF-TOKEN", value: "test-csrf", url: origin }]);
  const requests: string[] = [];
  let deleted = false;
  let granted = false;
  await page.route("http://localhost:5080/api/v1/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname;
    const headers = { "access-control-allow-origin": origin, "access-control-allow-credentials": "true", "access-control-allow-methods": "GET, PUT, DELETE, OPTIONS", "access-control-allow-headers": "content-type, accept, x-xsrf-token", "cache-control": "private, no-store" };
    const reply = (json: unknown, status = 200) => route.fulfill({ json, status, headers });
    if (request.method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    requests.push(path + url.search);
    if (path === "/api/v1/auth/me") return reply({ accountId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" });
    if (path === "/api/v1/user/me") return reply({ userId: accountId, displayName: "Fixture player", username: "fixture", avatarUrl: null });
    if (path === "/api/v1/performance/devices") return reply([]);
    if (path === "/api/v1/performance/experiences/mine") return reply([]);
    if (path === "/api/v1/performance/experiences") return reply({ items: [], page: 0, size: 12, hasNext: false, totalElements: 0 });
    if (path === "/api/v1/performance/sync-consent") {
      if (request.method() !== "GET") { expect(request.headers()["x-xsrf-token"]).toBe("test-csrf"); granted = request.method() === "PUT"; }
      return reply({ granted, grantedAt: granted ? startedAt : null, revokedAt: null });
    }
    if (request.method() === "DELETE" && path.startsWith("/api/v1/performance/sessions")) {
      expect(request.headers()["x-xsrf-token"]).toBe("test-csrf");
      if (options.deleteStatus) return reply({}, options.deleteStatus);
      deleted = true;
      return path.endsWith(sessionId) ? route.fulfill({ status: 204, headers }) : reply({ deletedSessions: 1 });
    }
    if (path === "/api/v1/hardware/profiles") return reply({ items: [], page: 0, size: 12, totalElements: 0, totalPages: 0 });
    if (path === "/api/v1/performance/sessions") return options.historyStatus ? reply({}, options.historyStatus) : reply({ items: options.empty || deleted ? [] : [{ id: sessionId, gameId: sessionId, gameTitle: "Recorded Fixture Game", hardwareProfileId: null, deviceLinkId: null, source: "MANUAL", status: "COMPLETED", startedAt, endedAt, durationSeconds: 3600, sampleCount: 2 }], page: 0, size: 20, hasNext: false, totalElements: options.empty || deleted ? 0 : 1 });
    if (path === `/api/v1/performance/sessions/${sessionId}/series`) return options.seriesStatus ? reply({}, options.seriesStatus) : reply({ sessionId, metric: url.searchParams.get("metric"), unit: "FPS", resolution: "RAW", downsampled: false, bucketMillis: null, aggregation: "NONE", totalSamples: 2, points: [{ at: startedAt, value: 60, min: 60, max: 60, count: 1 }, { at: endedAt, value: 80, min: 80, max: 80, count: 1 }] });
    if (path === `/api/v1/performance/sessions/${sessionId}/report`) return reply({ id: sessionId, sessionId, resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 70, p1LowFps: null, maxCpuTempC: null, maxGpuTempC: null, avgCpuUsagePercent: 0, avgGpuUsagePercent: null, notes: "Fixture manual report", source: "MANUAL", createdAt: endedAt, updatedAt: endedAt });
    return reply({}, 404);
  });
  return requests;
}

// Özel kayıtlar bölümü şimdilik gizli (SHOW_PRIVATE_RECORDS=false); bunu kullanan testler atlanır.
async function openPrivateRecords(page: Page) {
  await page.getByRole("button", { name: /Özel kayıtlarım ve gizlilik|My private records and privacy/ }).click();
}

for (const viewport of [{ width: 375, height: 812 }, { width: 768, height: 1024 }, { width: 1440, height: 1000 }]) {
  test.skip(`dashboard chart and report at ${viewport.width}px`, async ({ page }) => {
    await page.setViewportSize(viewport);
    const requests = await installFixture(page);
    await page.goto("/tr/performans/panel");
    await openPrivateRecords(page);
    const main = page.getByRole("main");
    await expect(main.getByRole("heading", { name: "Recorded Fixture Game", exact: true })).toBeVisible();
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", /noindex/);
    expect(requests.some((path) => path.includes("/series"))).toBe(false);
    await main.getByRole("button", { name: "Recorded Fixture Game oturumunu incele" }).click();
    await expect(main.getByRole("table")).toBeVisible();
    await expect(main.getByText("1920x1080")).toBeVisible();
    await expect(main.getByText("0 %", { exact: true })).toBeVisible();
    await expect(main.getByText(/Kullanıcının manuel kaydıdır/)).toBeVisible();
    expect(requests.find((path) => path.includes("/series"))).toContain("maxPoints=100");
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
    await page.screenshot({ path: `test-results/playwright/performance-${viewport.width}.png`, fullPage: true });
  });
}

test("performance page is the dashboard itself and guests are sent to sign in", async ({ page }) => {
  const requests = await installFixture(page, { guest: true });
  await page.goto("/en/performance");
  await expect(page).toHaveURL(/\/en\/login\?next=/);
  expect(requests.some((path) => path.startsWith("/api/v1/performance/"))).toBe(false);
  await page.goto("/en/performance/dashboard");
  await expect(page).toHaveURL(/\/en\/login\?next=/);
  expect(requests.some((path) => path.startsWith("/api/v1/performance/"))).toBe(false);
});

test("signed-in performance page opens the panel directly without devices or private records", async ({ page }) => {
  await installFixture(page);
  await page.goto("/tr/performans");
  await expect(page).toHaveURL(/\/tr\/performans\/panel/);
  await expect(page.getByRole("heading", { name: "Bağlı cihazlar" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Özel kayıtlarım ve gizlilik" })).toHaveCount(0);
  await expect(page.getByText("Masaüstü uygulaması")).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Performans panelini aç" })).toHaveCount(0);
});

test.skip("server failure stays separate from an empty hardware account", async ({ page }) => {
  await installFixture(page, { historyStatus: 503 });
  await page.goto("/tr/performans/panel");
  await openPrivateRecords(page);
  const main = page.getByRole("main");
  await expect(main.getByRole("alert")).toContainText("Bağımlı servis");
  await expect(main.getByText("Bu filtreye uyan kayıtlı oturum yok.")).toHaveCount(0);
});

test.skip("series failure does not hide a valid manual report", async ({ page }) => {
  await installFixture(page, { seriesStatus: 503 });
  await page.goto("/tr/performans/panel");
  await openPrivateRecords(page);
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Recorded Fixture Game oturumunu incele" }).click();
  await expect(main.getByRole("alert")).toContainText("Bağımlı servis");
  await expect(main.getByText("1920x1080")).toBeVisible();
  await expect(main.getByRole("table")).toHaveCount(0);
});

test.skip("English dark dashboard has readable labels and keyboard access", async ({ page }) => {
  await page.emulateMedia({ colorScheme: "dark", reducedMotion: "reduce" });
  await installFixture(page);
  await page.goto("/en/performance/dashboard");
  await openPrivateRecords(page);
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  const open = page.getByRole("button", { name: "Review Recorded Fixture Game session" });
  await open.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("table", { name: "FPS (FPS)" })).toBeVisible();
  await expect(page.getByText(/Manually entered by the user/)).toBeVisible();
  await page.screenshot({ path: "test-results/playwright/performance-dark-en.png", fullPage: true });
});

test.skip("single session deletion needs confirmation and clears its report and series after success", async ({ page }) => {
  await installFixture(page);
  await page.goto("/tr/performans/panel");
  await openPrivateRecords(page);
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Recorded Fixture Game oturumunu incele" }).click();
  await main.getByRole("button", { name: "Bu oturumu sil", exact: true }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Vazgeç" }).click();
  await expect(main.getByRole("table")).toBeVisible();
  await main.getByRole("button", { name: "Bu oturumu sil", exact: true }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Evet, kalıcı olarak sil" }).click();
  await expect(main.getByText("Bu filtreye uyan kayıtlı oturum yok.")).toBeVisible();
  await expect(main.getByRole("table")).toHaveCount(0);
  await expect(main.getByText("1920x1080")).toHaveCount(0);
  await expect(main.getByText("Performans kayıtları sunucu onayıyla silindi.")).toBeVisible();
});

test.skip("bulk deletion and sync consent use distinct confirmed actions", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  const requests = await installFixture(page);
  await page.goto("/en/performance/dashboard");
  await openPrivateRecords(page);
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Grant sync consent", exact: true }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Yes, grant consent" }).click();
  await expect(main.getByText("Sync consent is granted.", { exact: true })).toBeVisible();
  await main.getByRole("button", { name: "Delete all my performance sessions" }).click();
  await expect(page.getByRole("dialog")).toContainText("Hardware profiles, device links and sync consent are preserved");
  await page.getByRole("dialog").getByRole("button", { name: "Yes, permanently delete" }).click();
  await expect(main.getByText("No saved sessions match this filter.")).toBeVisible();
  await expect(main.getByText("Sync consent is granted.", { exact: true })).toBeVisible();
  expect(requests).toContain("/api/v1/performance/sessions?confirm=true");
  await page.screenshot({ path: "test-results/playwright/performance-privacy-375-en.png", fullPage: true });
});

test.skip("failed deletion preserves the visible records and requires review", async ({ page }) => {
  await installFixture(page, { deleteStatus: 503 });
  await page.goto("/tr/performans/panel");
  await openPrivateRecords(page);
  const main = page.getByRole("main");
  await main.getByRole("button", { name: "Tüm performans oturumlarımı sil" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Evet, kalıcı olarak sil" }).click();
  await expect(page.getByRole("dialog").getByRole("alert")).toContainText("Bağımlı servis");
  await expect(page.getByRole("dialog").getByRole("button", { name: "Önce güncel durumu kontrol et" })).toBeDisabled();
  await page.getByRole("dialog").getByRole("button", { name: "Güncel durumu kontrol et", exact: true }).click();
  await expect(main.getByRole("heading", { name: "Recorded Fixture Game", exact: true })).toBeVisible();
  await expect(main.getByText("Performans kayıtları sunucu onayıyla silindi.")).toHaveCount(0);
});
