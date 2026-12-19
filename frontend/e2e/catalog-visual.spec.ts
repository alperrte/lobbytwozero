import { expect, test, type Page } from "@playwright/test";

// Visual QA only: these records never enter the application or a real database.
const uid = (number: number) => `10000000-0000-0000-0000-${String(number).padStart(12, "0")}`;
const specifications = { capacityGb: null, clockMhz: null, coreCount: null, powerWatts: null, memoryType: null, socket: null, interfaceType: null, formFactor: null };
const catalog = [
  { id: uid(1), category: "CPU", model: "AMD Ryzen 7 7800X3D", specifications: { ...specifications, coreCount: 8, clockMhz: 4200, socket: "AM5", powerWatts: 120 } },
  { id: uid(2), category: "GPU", model: "NVIDIA GeForce RTX 5070", specifications: { ...specifications, capacityGb: 12, memoryType: "GDDR7", clockMhz: 2325, powerWatts: 250 } },
  { id: uid(3), category: "STORAGE", model: "Samsung 990 PRO 2TB", specifications: { ...specifications, capacityGb: 2000, interfaceType: "PCIe 4.0", formFactor: "M.2 2280" } },
  { id: uid(4), category: "RAM", model: "Corsair Vengeance RGB 32GB", specifications: { ...specifications, capacityGb: 32, clockMhz: 6000, memoryType: "DDR5", formFactor: "DIMM" } },
  { id: uid(5), category: "MOTHERBOARD", model: "MSI MPG B650 TOMAHAWK WIFI", specifications: { ...specifications, socket: "AM5", memoryType: "DDR5", formFactor: "ATX" } },
  { id: uid(7), category: "GPU", model: "NVIDIA GeForce RTX 4070 SUPER", specifications: { ...specifications, capacityGb: 12, memoryType: "GDDR6X", powerWatts: 220 } },
  { id: uid(8), category: "CPU", model: "AMD Ryzen 9 9900X", specifications: { ...specifications, coreCount: 12, socket: "AM5", powerWatts: 120 } }
].map((product) => ({ ...product, brands: [], status: "ACTIVE", version: 0 }));

async function fixture(page: Page, failure?: number | "network") {
  const calls: Array<{ path: string; method: string; query: string; body: unknown }> = [];
  await page.route("**/api/v1/hardware/**", async (route) => {
    const url = new URL(route.request().url());
    calls.push({ path: url.pathname, method: route.request().method(), query: url.search, body: route.request().postData() ? route.request().postDataJSON() : null });
    if (failure === "network") return route.abort();
    if (failure) return route.fulfill({ status: failure, json: { code: "TEST_ERROR" } });
    if (url.pathname.endsWith("/catalog/brands")) return route.fulfill({ json: { items: [], page: 0, size: 100, totalElements: 0, totalPages: 0 } });
    if (url.pathname.endsWith("/catalog/facets")) return route.fulfill({ json: { category: url.searchParams.get("category"), facets: { brandId: [], coreCount: [4, 8, 12, 16].map((value) => ({ value: String(value), label: String(value), count: 1 })) } } });
    if (url.pathname.endsWith("/catalog/products")) {
      const items = catalog.filter((item) => !url.searchParams.get("category") || item.category === url.searchParams.get("category"));
      return route.fulfill({ json: { items, page: 0, size: 12, totalElements: items.length, totalPages: 1 } });
    }
    const detail = url.pathname.match(/\/catalog\/products\/([^/]+)$/);
    if (detail) { const item = catalog.find((entry) => entry.id === detail[1]); return route.fulfill({ status: item ? 200 : 404, json: item ?? { code: "NOT_FOUND" } }); }
    if (url.pathname.endsWith("/comparisons/catalog-products")) {
      const body = route.request().postDataJSON();
      const convert = (id: string) => { const item = catalog.find((product) => product.id === id)!; return { id: item.id, category: item.category, modelName: item.model, quantity: null, specifications: item.specifications }; };
      return route.fulfill({ json: { left: convert(body.leftId), right: convert(body.rightId) } });
    }
    return route.fulfill({ status: 404, json: { code: "UNEXPECTED_TEST_REQUEST" } });
  });
  return calls;
}

const viewports = [{ width: 1672, height: 941 }, { width: 1440, height: 940 }, { width: 1920, height: 1080 }, { width: 768, height: 1024 }, { width: 375, height: 900 }];
for (const viewport of viewports) for (const theme of ["dark", "light"]) for (const locale of ["tr", "en"]) {
  test(`catalog reference ${viewport.width} ${theme} ${locale}`, async ({ page }) => {
    const errors: string[] = [];
    page.on("pageerror", (error) => errors.push(error.message));
    await fixture(page);
    await page.setViewportSize(viewport);
    await page.addInitScript((value) => { localStorage.setItem("ltz-theme", value); localStorage.setItem("ltz-transition", "minimal"); }, theme);
    await page.goto(locale === "tr" ? "/tr/donanimlar" : "/en/hardware");
    await expect(page.getByRole("heading", { name: catalog[0].model, exact: true })).toBeVisible();
    await page.evaluate(() => document.fonts.ready);
    const grid = page.getByTestId("catalog-grid");
    const columns = await grid.evaluate((element) => getComputedStyle(element).gridTemplateColumns.split(" ").length);
    // Sol filtre sütunu kaldırıldı; 1200px ve üstünde ızgara dört sütundur.
    expect(columns).toBe(viewport.width >= 1200 ? 4 : viewport.width === 768 ? 2 : 1);
    const card = await page.getByTestId("catalog-product").first().boundingBox();
    expect(card!.height).toBeLessThanOrEqual(400);
    expect(card!.height).toBeGreaterThan(280);
    if (viewport.width >= 1440) {
      // Geniş ekranda filtre paneli varsayılan kapalıdır ve düğme paneli açıp kapatır (diyalog düğmesi gizlidir).
      const toggle = page.getByRole("button", { name: locale === "tr" ? "Filtreler" : "Filters", exact: true });
      await expect(toggle).toHaveAttribute("aria-expanded", "false");
      // Araç çubuğu denetimleri navbar arama kutusu gibi yuvarlaktır (12px).
      for (const control of [toggle, page.locator("main input[type=search]"), page.getByRole("group").filter({ has: page.getByRole("button", { name: locale === "tr" ? "Izgara" : "Grid" }) })]) {
        expect(await control.evaluate((element) => parseFloat(getComputedStyle(element).borderTopLeftRadius))).toBeGreaterThanOrEqual(12);
      }
      await expect(page.locator("#catalog-filter-panel")).toBeHidden();
      await toggle.click();
      await expect(toggle).toHaveAttribute("aria-expanded", "true");
      await expect(page.locator("#catalog-filter-panel")).toBeVisible();
      await toggle.click();
      await expect(toggle).toHaveAttribute("aria-expanded", "false");
      await expect(page.locator("#catalog-filter-panel")).toBeHidden();
      await toggle.click();
      await expect(page.locator("#catalog-filter-panel")).toBeVisible();
      // Banner kartı kaldırıldı; sayfa başlığı yalnız ekran okuyucu için kalır.
      await expect(page.locator("main header")).toHaveCount(0);
      await expect(page.getByRole("heading", { level: 1 })).toHaveCount(1);
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
    await page.emulateMedia({ reducedMotion: "reduce" });
    await page.screenshot({
      path: `test-results/catalog-visual/catalog-${viewport.width}-${theme}-${locale}.png`,
      animations: "disabled",
      style: "nextjs-portal { display: none; }"
    });
    expect(errors).toEqual([]);
  });
}

for (const failure of [401, 503, "network"] as const) {
  test(`catalog error remains readable ${failure}`, async ({ page }) => {
    await fixture(page, failure);
    await page.goto("/tr/donanimlar");
    await expect(page.locator("main").getByRole("alert")).toBeVisible();
    await expect(page.locator("main").getByRole("alert")).toHaveCount(1);
    await expect(page.getByTestId("catalog-product")).toHaveCount(0);
    await expect(page.locator("main").getByRole("alert")).toContainText(failure === 401 ? "Oturum" : failure === 503 ? "kullanılamıyor" : "Bağlantı");
    await page.screenshot({ path: `test-results/catalog-visual/error-${failure}.png` });
  });
}

for (const width of [1672, 375]) for (const theme of ["dark", "light"]) {
  test(`catalog selection bar and comparison API ${width} ${theme}`, async ({ page }) => {
    const calls = await fixture(page);
    await page.setViewportSize({ width, height: width === 375 ? 900 : 941 });
    await page.addInitScript((value) => localStorage.setItem("ltz-theme", value), theme);
    await page.goto("/tr/donanimlar");
    const first = page.getByRole("checkbox", { name: `Karşılaştırmak için ${catalog[0].model} seç`, exact: true });
    await first.check();
    const bar = page.getByRole("region", { name: "Donanım karşılaştırma" });
    await expect(bar.getByRole("button", { name: "Karşılaştırmayı aç" })).toBeDisabled();
    await page.getByRole("checkbox", { name: `Karşılaştırmak için ${catalog[6].model} seç`, exact: true }).check();
    await page.evaluate(() => window.scrollTo(0, 0));
    await expect(bar).toBeInViewport();
    await expect(bar).toContainText(catalog[0].model);
    await expect(bar).toContainText(catalog[6].model);
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
    await page.screenshot({ path: `test-results/catalog-visual/comparison-${width}-${theme}.png` });
    await bar.getByRole("button", { name: "Karşılaştırmayı aç" }).click();
    await expect(page).toHaveURL(new RegExp(`/tr/donanimlar/karsilastir\\?ids=${uid(1)}(,|%2C)${uid(8)}`));
    await expect(page.getByRole("columnheader", { name: new RegExp(catalog[0].model) })).toBeVisible();
    expect([...new Set(calls.filter((call) => /\/catalog\/products\/[^/]+$/.test(call.path)).map((call) => call.path.split("/").pop()))].sort()).toEqual([uid(1), uid(8)]);
    await page.goBack();
    await bar.getByRole("button", { name: `${catalog[0].model} ürününü karşılaştırmadan çıkar`, exact: true }).click();
    await expect(first).not.toBeChecked();
    await bar.getByRole("button", { name: "Temizle", exact: true }).click();
    await expect(bar).toHaveCount(0);
  });
}

test("catalog category overflow and mobile technical filters preserve the API contract", async ({ page }) => {
  const calls = await fixture(page);
  await page.setViewportSize({ width: 375, height: 900 });
  await page.goto("/tr/donanimlar?q=Ryzen");
  const categories = page.getByRole("navigation", { name: "Donanım kategorileri" });
  await expect(categories.getByRole("button")).toHaveCount(5);
  await expect(page.getByRole("combobox", { name: "Diğer donanım kategorileri" })).toHaveCount(0);
  await categories.getByRole("button", { name: "Depolama" }).click();
  await expect(page).toHaveURL(/category=STORAGE/);
  await expect(page.getByRole("heading", { name: "Samsung 990 PRO 2TB", exact: true })).toBeVisible();
  await categories.getByRole("button", { name: "İşlemci" }).click();
  await expect(page).toHaveURL(/category=CPU/);
  await page.getByRole("button", { name: "Filtreler", exact: true }).click();
  const dialog = page.locator("#catalog-filter-panel");
  await dialog.getByRole("combobox", { name: "Çekirdek sayısı", exact: true }).click();
  // Seçenek listesi gövdeye taşınır (portal); panelin içinde değil sayfada aranır.
  await page.getByRole("option", { name: "8", exact: true }).click();
  await page.keyboard.press("Escape");
  await dialog.getByRole("button", { name: "Filtreleri uygula" }).click();
  await expect(dialog).not.toBeVisible();
  await expect(page).toHaveURL(/coreCount=8/);
  await expect.poll(() => calls.some((call) => call.path.endsWith("/catalog/products") && call.query.includes("category=CPU") && call.query.includes("coreCount=8") && call.query.includes("q=Ryzen"))).toBe(true);
  await page.getByRole("button", { name: "Liste", exact: true }).click();
  await expect(page.getByRole("button", { name: "Liste", exact: true })).toHaveAttribute("aria-pressed", "true");
  await page.screenshot({ path: "test-results/catalog-visual/list-375.png" });
});

test("catalog keeps the previous results visible while a search is loading", async ({ page }) => {
  await fixture(page);
  let release: () => void = () => undefined;
  const gate = new Promise<void>((resolve) => { release = resolve; });
  await page.route("**/api/v1/hardware/catalog/products?*q=*", async (route) => {
    await gate;
    const items = catalog.filter((item) => item.model.includes("Ryzen"));
    await route.fulfill({ json: { items, page: 0, size: 12, totalElements: items.length, totalPages: 1 } });
  });
  await page.goto("/tr/donanimlar");
  const cards = page.getByTestId("catalog-product");
  await expect(cards).toHaveCount(catalog.length);
  await page.locator("main input[type=search]").fill("ryzen");
  const grid = page.getByTestId("catalog-grid");
  await expect(grid).toHaveAttribute("data-stale", "true");
  // Yanıt gelene kadar kartlar yerinde kalır; iskelet kartlar çıkmaz ve liste boşalmaz.
  await expect(cards).toHaveCount(catalog.length);
  await expect(page.getByRole("status", { name: "Yükleniyor" })).toHaveCount(0);
  release();
  await expect(cards).toHaveCount(2);
  await expect(grid).toHaveAttribute("data-stale", "false");
});

test("catalog main error retries without duplicating the manufacturer failure", async ({ page }) => {
  await fixture(page, 503);
  await page.goto("/tr/donanimlar");
  const error = page.locator("main").getByRole("alert");
  await expect(error).toHaveCount(1);
  await fixture(page);
  await error.getByRole("button", { name: "Yeniden yükle" }).click();
  await expect(page.getByRole("heading", { name: catalog[0].model, exact: true })).toBeVisible();
  await expect(error).toHaveCount(0);
  await page.getByRole("button", { name: "Filtreler", exact: true }).click();
  await expect(page.getByText("Seçenekler yüklenemedi; filtreler şimdilik kullanılamıyor.")).toBeVisible();
  await page.locator("#catalog-filter-panel").getByRole("button", { name: "Yeniden yükle" }).click();
  await expect(page.locator("#catalog-filter-panel").getByRole("combobox", { name: "Marka", exact: true })).toBeEnabled();
});
