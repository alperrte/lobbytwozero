import { expect, test, type Page, type Route } from "@playwright/test";
import { installAuthorCards } from "./fixtures/author-cards";
import { chooseOption } from "./fixtures/select";

// Test-only backend fixtures. No fixture is imported by the application.
const firstId = "00000000-0000-0000-0000-000000000001";
const secondId = "00000000-0000-0000-0000-000000000002";
const profileId = "00000000-0000-0000-0000-000000000010";
const now = "2026-11-07T00:00:00Z";
const specs = { capacityGb: null, clockMhz: 3600, coreCount: 8, powerWatts: 65, memoryType: null, socket: "Test socket", interfaceType: null, formFactor: null };
const products = [firstId, secondId].map((id, index) => ({ id, category: "CPU", model: `Fixture CPU ${index + 1}`, brands: [], specifications: specs, status: "ACTIVE", version: 0,
  reviewSummary: index === 0 ? { reviewCount: 3, averageRating: 4.5 } : { reviewCount: 0, averageRating: null } }));
const profile = { id: profileId, name: "Fixture computer", deviceType: "DESKTOP", caseColor: "BLACK", source: "MANUAL", version: 0, createdAt: now, updatedAt: now };
// LTZ Atölyesi için beş kategoride katalog ürünü; üretici model adından okunur.
const part = (index: number, category: string, model: string, typed: Record<string, unknown> = {}) => ({ id: `20000000-0000-0000-0000-00000000000${index}`, category, model, brands: [], specifications: { ...specs, socket: null }, status: "ACTIVE", version: 0, source: { typedSpecifications: typed } });
const workshopParts = [
  part(1, "CPU", "Ryzen 7 7800X3D"), part(2, "MOTHERBOARD", "B650 Tomahawk"), part(3, "RAM", "Vengeance 32 GB", { moduleCount: { number: 2, text: null, unit: null } }),
  part(4, "STORAGE", "990 Pro 2 TB"), part(5, "GPU", "GeForce RTX 4070 Super"), part(6, "GPU", "Radeon RX 7800 XT")
];
const seededComponents = () => workshopParts.slice(0, 5).map((item, index) => ({ id: `00000000-0000-0000-0000-0000000001${index}0`, category: item.category, productId: item.id, modelName: item.model, brandName: null, brandId: null, quantity: 1, source: "MANUAL", version: 0, specifications: specs }));
const deal = { id: secondId, category: "HARDWARE", title: "Fixture deal", body: "Fixture deal description", sourceName: "Fixture store", sourceUrl: "https://store.example.test/offer", oldPrice: 200, newPrice: 150, currency: "TRY", endsAt: null, expired: false, status: "VISIBLE", upvoteCount: 2, downvoteCount: 1, commentCount: 0, viewerVoted: false, viewerVote: null, image: null, mine: false, version: 0, createdAt: now, updatedAt: now };
const reviewerId = "00000000-0000-0000-0000-000000000020";
const review = { id: secondId, productId: firstId, authorId: reviewerId, body: "Fixture experience", rating: 4, status: "VISIBLE", version: 0, ownedByActor: false, createdAt: now, updatedAt: now };
const paged = (items: unknown[], page = 0) => ({ items, page, size: 12, totalElements: items.length, totalPages: items.length ? 1 : 0 });
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aHDsAAAAASUVORK5CYII=", "base64");

function cors(page: Page) {
  return { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" };
}

async function signInFixture(page: Page, baseURL: string | undefined) {
  await page.context().addCookies([{ name: "ltz_session", value: "1", url: new URL(baseURL!).origin }]);
  await page.route("**/api/v1/auth/me", (route) => route.fulfill({
    json: { accountId: profileId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" },
    headers: cors(page),
  }));
}

async function installHardware(page: Page, options: { empty?: boolean; status?: number; conflict?: boolean; workshop?: boolean; seeded?: boolean; rejectCategory?: string } = {}) {
  // Existing gateway double-submit contract: keep fixture mutations away from the live Auth service.
  await page.context().addCookies([{ name: "XSRF-TOKEN", value: "fixture-csrf", url: "http://localhost:5101" }]);
  let computer: typeof profile | undefined = options.empty ? undefined : { ...profile };
  let components: Array<Record<string, unknown>> = options.seeded ? seededComponents() : [];
  const catalog = [...products, ...workshopParts];
  let reviews: Array<typeof review> = [{ ...review }];
  let privacy = { profileId, profileVersion: 0, visibility: "PRIVATE", fields: {}, categories: {} };
  const calls: Array<{ method: string; path: string; body: Record<string, unknown>; query: string }> = [];
  async function respond(route: Route, value: unknown, status = 200) {
    await route.fulfill({ status, contentType: "application/json", headers: { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" }, ...(status === 204 ? {} : { body: JSON.stringify(value) }) });
  }
  // Değerlendirme yazarının adı User toplu kart ucundan gelir; yalnız yabancı yazarın kartı döner.
  await installAuthorCards(page, [{ userId: reviewerId, username: "fixture", displayName: "Fixture Oyuncu" }]);
  await page.route("**/api/v1/hardware/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname.replace("/api/v1/hardware", "");
    const method = request.method();
    const body = request.postData() ? request.postDataJSON() : {};
    calls.push({ method, path, body, query: url.search });
    if (method === "OPTIONS") return respond(route, null, 204);
    if (options.status) return respond(route, { code: "TEST_ERROR" }, options.status);
    if (path === "/catalog/brands") return respond(route, paged([]));
    if (path === "/catalog/facets") return respond(route, { category: "CPU", facets: { brandId: [{ value: "30000000-0000-0000-0000-000000000001", label: "Maker", count: 1 }], coreCount: [{ value: "4", label: "4", count: 1 }, { value: "8", label: "8", count: 1 }] } });
    if (path === "/catalog/products") return respond(route, paged(options.workshop ? workshopParts.filter((item) => item.category === url.searchParams.get("category")) : options.empty ? [] : products));
    if (/^\/catalog\/products\/[^/]+$/.test(path)) return respond(route, catalog.find((item) => path.endsWith(item.id)) ?? {}, catalog.some((item) => path.endsWith(item.id)) ? 200 : 404);
    if (path === "/comparisons/catalog-products") return respond(route, { left: { ...products[0], modelName: products[0].model }, right: { ...products[1], modelName: products[1].model } });
    // Öneri ucu: fixture ürünlerinde güvenilir ölçüt yok; gerçek uç gibi yalnız yetersiz veri sonucu döner.
    if (path === "/comparisons/catalog-products/insights") return respond(route, { category: "CPU", productIds: products.slice(0, 2).map((item) => item.id), overall: "INSUFFICIENT_DATA", criteria: [] });
    if (path === "/comparisons/components") return respond(route, { left: { ...products[0], modelName: products[0].model }, right: { ...products[1], modelName: products[1].model } });
    if (path === "/profiles/statistics") return respond(route, { totalProfiles: computer ? 1 : 0, profilesByDeviceType: {}, totalComponentEntries: components.length, totalComponentUnits: components.reduce((sum, item) => sum + Number(item.quantity), 0), componentsByCategory: {}, recordedRamCapacityGb: 0, ramUnitsWithoutCapacity: 0, recordedStorageCapacityGb: 0, storageUnitsWithoutCapacity: 0 });
    if (path === "/profiles" && method === "GET") return respond(route, paged(computer ? [computer] : []));
    if (path === "/profiles" && method === "POST") { computer = { ...profile, ...body }; return respond(route, computer, 201); }
    if (path === `/profiles/${profileId}`) {
      if (!computer) return respond(route, {}, 404);
      if (method === "PUT") { expect(body.profileVersion).toBe(computer.version); computer = { ...computer, name: body.name, deviceType: body.deviceType, caseColor: body.caseColor ?? computer.caseColor, version: computer.version + 1 }; return respond(route, computer); }
      if (method === "DELETE") { expect(Number(url.searchParams.get("profileVersion"))).toBe(computer.version); computer = undefined; components = []; return respond(route, null, 204); }
      return respond(route, { profile: computer, components, page: 0, size: 20, totalComponents: components.length, totalPages: components.length ? 1 : 0 });
    }
    if (path.includes("/components")) {
      if (options.conflict) return respond(route, { code: "DATA_CONFLICT" }, 409);
      if (!computer) return respond(route, {}, 404);
      // Sunucu doğrulaması bu kategorideki parçayı reddeder (profil oluşmuş, kayıt yarım kalmıştır).
      if (options.rejectCategory && method !== "DELETE" && body.category === options.rejectCategory) return respond(route, { code: "VALIDATION_FAILED" }, 422);
      if (method === "DELETE") { expect(Number(url.searchParams.get("profileVersion"))).toBe(computer.version); components = components.filter((item) => !path.endsWith(String(item.id))); computer.version++; return respond(route, null, 204); }
      expect(body.profileVersion).toBe(computer.version);
      const componentId = method === "PUT" ? path.split("/").at(-1) : `00000000-0000-0000-0000-00000000000${components.length + 3}`;
      const item = { id: componentId, ...body, modelName: body.modelName ?? catalog.find((entry) => entry.id === body.productId)?.model ?? products[0].model, brandName: body.brandName ?? null, brandId: body.brandId ?? null, productId: body.productId ?? null, source: "MANUAL", version: 0, specifications: { ...specs, ...body.specifications } };
      components = [...components.filter((entry) => entry.id !== componentId), item]; computer.version++;
      return respond(route, { component: item, profileVersion: computer.version });
    }
    if (path.endsWith("/privacy")) {
      if (method === "PUT") { expect(body.profileVersion).toBe(computer?.version); computer!.version++; privacy = { ...privacy, ...body, profileVersion: computer!.version }; }
      return respond(route, { ...privacy, profileVersion: computer?.version ?? 0 });
    }
    if (path === "/reviews/mine") return respond(route, paged(reviews.filter((item) => item.ownedByActor)));
    if (path.endsWith("/reports")) return respond(route, { id: firstId, deliveryStatus: "PENDING" }, 201);
    if (path === `/catalog/products/${firstId}/reviews`) {
      if (method === "POST") { reviews.push({ ...review, id: firstId, authorId: profileId, body: body.body, rating: body.rating, ownedByActor: true }); return respond(route, reviews.at(-1), 201); }
      return respond(route, { ...paged(options.empty ? [] : reviews), summary: { ratedReviews: reviews.length, averageRating: 4 } });
    }
    if (path.startsWith("/reviews/")) {
      if (method === "PUT") { const existing = reviews.find((item) => path.endsWith(item.id))!; expect(body.reviewVersion).toBe(existing.version); Object.assign(existing, { body: body.body, rating: body.rating, version: existing.version + 1 }); return respond(route, existing); }
      if (method === "DELETE") { const existing = reviews.find((item) => path.endsWith(item.id))!; expect(Number(url.searchParams.get("reviewVersion"))).toBe(existing.version); reviews = reviews.filter((item) => !path.endsWith(item.id)); return respond(route, null, 204); }
    }
    if (path === "/deal-posts") return respond(route, paged(options.empty ? [] : [deal]));
    if (path === `/deal-posts/${secondId}`) return respond(route, deal);
    if (path === `/deal-posts/${secondId}/comments`) return respond(route, paged([]));
    if (path === `/deal-posts/${secondId}/vote`) {
      const direction = method === "PUT" ? url.searchParams.get("direction") : null;
      return respond(route, { voted: direction !== null, upvoteCount: direction === "UP" ? 3 : 2, downvoteCount: direction === "DOWN" ? 2 : 1, viewerVote: direction });
    }
    if (path === "/deal-posts/link-preview") return respond(route, { status: "OK", title: "Bağlantı başlığı", description: "Bağlantıdan gelen açıklama", image: null });
    return respond(route, { code: "UNEXPECTED_TEST_REQUEST" }, 404);
  });
  return calls;
}

test("katalog arama/filtre URL'si, karşılaştırma ve dil değişimi", async ({ page }) => {
  const calls = await installHardware(page);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/tr/donanimlar?category=CPU");
  await expect(page.getByRole("heading", { name: "Fixture CPU 1" })).toBeVisible();
  await expect(page.getByText("4,5 / 5 · 3 değerlendirme", { exact: true })).toBeVisible();
  await expect(page.getByText("Henüz değerlendirme yok", { exact: true })).toBeVisible();
  await page.getByRole("searchbox", { name: "Model ara" }).fill("new model");
  await expect.poll(() => calls.some((call) => call.query.includes("q=new+model"))).toBe(true);
  // Filtre paneli varsayılan kapalıdır; düğmeyle açılır.
  await page.getByRole("button", { name: "Filtreler", exact: true }).click();
  await page.locator('input[name="minClockMhz"]').fill("5000");
  await page.locator('input[name="maxClockMhz"]').fill("3000");
  await page.getByRole("button", { name: "Filtreleri uygula" }).click();
  await expect(page.locator('input[name="maxClockMhz"]:invalid')).toHaveCount(1);
  await page.locator('input[name="minClockMhz"]').fill("2000");
  await page.getByRole("combobox", { name: "Çekirdek sayısı", exact: true }).click();
  await page.getByRole("option", { name: "8", exact: true }).click();
  await page.keyboard.press("Escape");
  await page.getByRole("combobox", { name: "Marka", exact: true }).click();
  await page.getByRole("option", { name: "Maker", exact: true }).click();
  await page.keyboard.press("Escape");
  await page.getByRole("button", { name: "Filtreleri uygula" }).click();
  await expect(page).toHaveURL(/brandId=30000000/);
  expect(new URL(page.url()).searchParams.get("category")).toBe("CPU");
  expect(new URL(page.url()).searchParams.getAll("coreCount")).toEqual(["8"]);
  expect(new URL(page.url()).searchParams.get("minClockMhz")).toBe("2000");
  await page.goBack();
  await expect(page).not.toHaveURL(/brandId=30000000/);
  await page.goForward();
  await expect(page).toHaveURL(/brandId=30000000/);
  await page.getByRole("button", { name: "Karşılaştırmaya ekle", exact: true }).nth(0).click();
  await page.getByRole("button", { name: "Karşılaştırmaya ekle", exact: true }).click();
  await page.getByRole("button", { name: "Karşılaştırmayı aç", exact: true }).click();
  await expect(page).toHaveURL(/\/tr\/donanimlar\/karsilastir\?ids=/);
  await expect(page.getByRole("dialog")).toHaveCount(0);
  const view = page.getByTestId("comparison-view");
  await expect(view).toBeVisible();
  await expect(view.getByRole("columnheader", { name: /Fixture CPU 1/ })).toBeVisible();
  await expect(view.getByRole("status")).toContainText("aynı");
  await expect(view.getByRole("button", { name: "Yalnız farklıları göster" })).toBeVisible();
  await expect(page.getByTestId("comparison-insights")).toBeVisible();
  await expect(page.getByTestId("insights-error")).toHaveCount(0);
  await page.getByRole("link", { name: "Fixture CPU 1", exact: true }).click();
  await expect(page).toHaveURL(`/tr/donanimlar/${firstId}`);
  await expect(page.getByRole("heading", { name: "Fixture CPU 1", exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Dil: Türkçe" }).click();
  await page.getByRole("menuitemradio", { name: "English" }).click();
  // Ortak dil menüsü boş sorguyu da taşıdığı için adres sonunda tek bir `?` kalabilir; yol aynıdır.
  await expect(page).toHaveURL(new RegExp(`/en/hardware/${firstId}\\??$`));
  // Dil değişimi tam belge yüklemesidir; paralel koşuda ilk boyama 5 sn'yi aşabildiği için bekleme uzatıldı.
  await expect(page.getByRole("heading", { name: "Technical specifications" })).toBeVisible({ timeout: 15_000 });
});

test("bekleyen katalog araması kategori seçimine eklenir, geri dönünce yeniden uygulanmaz", async ({ page }) => {
  const calls = await installHardware(page);
  await page.goto("/tr/donanimlar");
  await expect(page.getByRole("heading", { name: "Fixture CPU 1" })).toBeVisible();
  const search = page.getByRole("searchbox", { name: "Model ara" });
  await search.fill("Ryzen");
  await page.getByRole("button", { name: "İşlemci", exact: true }).click();
  await expect.poll(() => calls.some(({ path, query }) => {
    const params = new URLSearchParams(query);
    return path === "/catalog/products" && params.get("category") === "CPU" && params.get("q") === "Ryzen";
  })).toBe(true);
  await expect(search).toHaveValue("Ryzen");
  await page.goBack();
  await expect(page).toHaveURL("/tr/donanimlar");
  await expect(search).toHaveValue("");
  await page.goForward();
  await expect(search).toHaveValue("Ryzen");
});

test("bilgisayar oluşturma, görünürlük ayarı ve silme", async ({ page }) => {
  const calls = await installHardware(page, { empty: true });
  await page.goto("/tr/profil/bilgisayarlarim");
  await page.getByTestId("workshop-first-run").getByRole("button", { name: "Kuruluma başla" }).click();
  await expect(page.getByLabel("Bilgisayar adı", { exact: true })).toBeFocused();
  await page.getByLabel("Bilgisayar adı", { exact: true }).fill("My test computer");
  await page.getByRole("button", { name: "Bilgisayarı kaydet", exact: true }).click();
  await expect(page.getByRole("button", { name: "My test computer", pressed: true })).toBeVisible();
  expect(calls.find((call) => call.method === "POST" && call.path === "/profiles")!.body).toEqual({ name: "My test computer", deviceType: "DESKTOP", caseColor: "BLACK" });
  // Görünürlük ayarı "Bilgisayar Bilgilerim" başlığındadır; sayfanın altında ayrı bölüm yoktur.
  const visibility = page.getByTestId("workshop-summary").getByTestId("profile-visibility");
  await chooseOption(visibility.getByLabel("Bilgisayarın görünürlüğü"), "FRIENDS");
  await visibility.getByRole("button", { name: "Kaydet", exact: true }).click();
  await expect(visibility.getByText("Değişiklik kaydedildi.")).toBeVisible();
  expect(calls.find((call) => call.method === "PUT" && call.path.endsWith("/privacy"))!.body).toMatchObject({ visibility: "FRIENDS", profileVersion: 0 });
  await page.reload();
  await expect(page.getByTestId("workshop-summary").getByLabel("Bilgisayarın görünürlüğü")).toHaveText("Arkadaşlar");
  await page.getByTestId("workshop-summary").getByRole("button", { name: "Bilgisayarı sil" }).click();
  await page.getByRole("button", { name: "Silmeyi onayla" }).click();
  await expect(page.getByRole("heading", { name: "İlk bilgisayarını kur" })).toBeVisible();
});

test("bilgisayarımda sonraki sayfadaki parça Atölyede görünür ve silinince kalan bileşenlere dönülür", async ({ page }) => {
  await installHardware(page);
  const savedComponents = Array.from({ length: 21 }, (_, index) => ({
    ...seededComponents()[0],
    id: `00000000-0000-0000-0000-${String(100 + index).padStart(12, "0")}`,
    productId: null,
    category: index === 20 ? "GPU" : "CPU",
    modelName: index === 20 ? "Test ekran kartı" : `Test işlemci ${index + 1}`,
  }));
  let version = 0;
  const lastComponent = savedComponents[20];
  await page.route(`**/api/v1/hardware/profiles/${profileId}?*`, async (route) => {
    const pageNumber = Number(new URL(route.request().url()).searchParams.get("page"));
    await route.fulfill({ headers: cors(page), json: {
      profile: { ...profile, version }, components: savedComponents.slice(pageNumber * 20, (pageNumber + 1) * 20),
      page: pageNumber, size: 20, totalComponents: savedComponents.length, totalPages: Math.ceil(savedComponents.length / 20),
    } });
  });
  await page.route(`**/api/v1/hardware/profiles/${profileId}/components/${lastComponent.id}?*`, async (route) => {
    expect(route.request().method()).toBe("DELETE");
    savedComponents.pop();
    version++;
    await route.fulfill({ status: 204, headers: cors(page) });
  });
  await page.goto("/tr/profil/bilgisayarlarim");
  await expect(page.getByTestId("workshop-info-GPU")).toContainText(lastComponent.modelName);
  await page.getByTestId("workshop-info-GPU").getByRole("button", { name: "Ekran kartı kaldır" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Kaldır", exact: true }).click();
  await expect(page.getByTestId("workshop-info-GPU")).not.toContainText(lastComponent.modelName);
});

/** Konsol hataları ve hydration uyarıları; atölye testlerinde boş kalmalıdır. */
function collectProblems(page: Page) {
  const problems: string[] = [];
  page.on("pageerror", (error) => problems.push(error.message));
  page.on("console", (message) => { if (message.type() === "error" || /hydrat/i.test(message.text())) problems.push(message.text()); });
  return problems;
}

async function pickPart(page: Page, trigger: string, model: string) {
  await page.getByTestId("workshop-builder").getByRole("button", { name: trigger, exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: new RegExp(model) }).click();
  await expect(dialog).toHaveCount(0);
}

/** Renk radyosu görsel olarak gizlidir; kullanıcı gibi etiketine tıklanır ve seçim doğrulanır. */
async function pickColor(page: Page, label: string) {
  await page.getByRole("group", { name: "Kasa rengi" }).getByText(label, { exact: true }).click();
  await expect(page.getByRole("radio", { name: label })).toBeChecked();
}

test("atölye: eksik parça rehberi, tam kurulum kaydı, otomatik montaj ve yeniden oynatma", async ({ page }) => {
  test.setTimeout(90_000);
  const problems = collectProblems(page);
  const calls = await installHardware(page, { empty: true, workshop: true });
  await page.goto("/tr/profil/bilgisayarlarim");
  const stage = page.getByTestId("workshop-stage");
  await expect(stage).toHaveAttribute("data-assembly", "incomplete");
  await expect(page.getByRole("list", { name: "Montaj sırası" })).toHaveCount(0);
  await expect(page.getByTestId("workshop-missing")).toContainText("Montaja başlamak için parçalarını seç");
  await expect(page.getByTestId("workshop-status")).toHaveText("Montaj için 5 parça eksik.");
  await expect(page.getByRole("button", { name: "Montajı başlat" })).toBeDisabled();

  await page.getByLabel("Bilgisayar adı", { exact: true }).fill("Atölye kasası");
  await pickColor(page, "Beyaz");
  await expect(stage).toHaveAttribute("data-case-color", "WHITE");
  // Rehberdeki düğme ilk eksik parçanın (form sırasıyla işlemci) seçicisini açar.
  await page.getByTestId("workshop-missing").getByRole("button", { name: "Eksik parçayı seç" }).click();
  await expect(page.getByRole("dialog")).toContainText("İşlemci");
  await page.getByRole("dialog").getByRole("button", { name: /Ryzen 7 7800X3D/ }).click();
  await expect(stage).toHaveAttribute("data-cpu-vendor", "AMD");
  await pickPart(page, "Anakart seç", "B650 Tomahawk");
  await pickPart(page, "Bellek seç", "Vengeance 32 GB");
  await expect(stage).toHaveAttribute("data-ram-sticks", "2");
  await pickPart(page, "Ekran kartı seç", "GeForce RTX 4070 Super");
  await expect(page.getByTestId("workshop-status")).toHaveText("Montaj için 1 parça eksik.");
  await pickPart(page, "Depolama seç", "990 Pro 2 TB");
  await expect(page.getByTestId("workshop-missing")).toHaveCount(0);
  await expect(stage).toHaveAttribute("data-gpu-vendor", "NVIDIA");

  await page.getByRole("button", { name: "Bilgisayarı kaydet" }).click();
  await expect(page.getByTestId("workshop-summary")).toBeVisible();
  expect(calls.find((call) => call.method === "POST" && call.path === "/profiles")!.body).toEqual({ name: "Atölye kasası", deviceType: "DESKTOP", caseColor: "WHITE" });
  const saved = calls.filter((call) => call.method === "POST" && call.path.endsWith("/components"));
  expect(saved.map((call) => [call.body.category, call.body.profileVersion])).toEqual([["MOTHERBOARD", 0], ["CPU", 1], ["RAM", 2], ["STORAGE", 3], ["GPU", 4]]);
  await expect(page.getByRole("heading", { name: "Kurulumu düzenle" })).toBeVisible();
  await expect(page.getByText("Kurulum kaydedildi.")).toBeVisible();
  await expect(page.getByTestId("workshop-first-run")).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Atölye kasası", pressed: true })).toBeVisible();
  const summary = page.getByTestId("workshop-summary");
  await expect(summary.getByRole("heading", { name: "Bilgisayar Bilgilerim" })).toBeVisible();
  await expect(summary).toContainText("Atölye kasası / Beyaz kasa");

  // Headless Chromium WebGL'i yazılımla sunar; yeni bilgisayar sahnesi kurulduğunda montaj kendiliğinden oynar.
  // Sahne görünür alanda değilken çizim (ve montaj zamanı) durur; kayıttan sonra sayfa özetteyse sahneye dönülür.
  await expect(stage).toHaveAttribute("data-stage-mode", "3d", { timeout: 30_000 });
  await stage.scrollIntoViewIfNeeded();
  await expect(stage).toHaveAttribute("data-assembly", /playing|done/, { timeout: 15_000 });
  await expect(stage).toHaveAttribute("data-assembly", "done", { timeout: 30_000 });
  await expect(page.getByTestId("workshop-status")).toHaveText("Montaj tamamlandı.");
  await page.screenshot({ path: "test-results/screens/workshop-final-1440-tr.png" });

  await page.getByRole("button", { name: "Montajı yeniden oynat" }).first().click();
  await expect(stage).toHaveAttribute("data-assembly", "playing");
  await expect(page.getByTestId("workshop-status")).toContainText("Takılıyor:");
  await page.getByRole("button", { name: "Montajı atla" }).click();
  await expect(stage).toHaveAttribute("data-assembly", "done");
  await page.getByRole("button", { name: "Görsel görünüm" }).click();
  await expect(stage).toHaveAttribute("data-stage-mode", "image");
  await expect(stage.getByRole("img", { name: "Beyaz kasa içinde tamamlanmış LTZ Atölyesi kurulumu" })).toBeVisible();

  // Yenileme sonrası kurulum sunucudan geri okunur: ad, kasa rengi ve beş parça korunur, ilk kurulum çağrısı dönmez.
  await page.reload();
  await expect(page.getByRole("button", { name: "Atölye kasası", pressed: true })).toBeVisible();
  await expect(page.getByTestId("workshop-first-run")).toHaveCount(0);
  await expect(page.getByTestId("workshop-summary")).toContainText("Atölye kasası / Beyaz kasa");
  await expect(stage).toHaveAttribute("data-case-color", "WHITE");
  for (const [slot, model] of [["CPU", "Ryzen 7 7800X3D"], ["MOTHERBOARD", "B650 Tomahawk"], ["RAM", "Vengeance 32 GB"], ["GPU", "GeForce RTX 4070 Super"], ["STORAGE", "990 Pro 2 TB"]]) {
    await expect(page.getByTestId(`workshop-info-${slot}`)).toContainText(model);
  }
  expect(problems).toEqual([]);
});

test("atölye: parça kaydı reddedilirse başarı yazmaz; oluşan profil listede kalır, seçimler korunur", async ({ page }) => {
  test.setTimeout(90_000);
  const calls = await installHardware(page, { empty: true, workshop: true, rejectCategory: "STORAGE" });
  await page.goto("/tr/profil/bilgisayarlarim");
  await expect(page.getByTestId("workshop-first-run")).toBeVisible();
  await page.getByLabel("Bilgisayar adı", { exact: true }).fill("Yarım kasa");
  for (const [trigger, model] of [["İşlemci seç", "Ryzen 7 7800X3D"], ["Anakart seç", "B650 Tomahawk"], ["Bellek seç", "Vengeance 32 GB"], ["Ekran kartı seç", "GeForce RTX 4070 Super"], ["Depolama seç", "990 Pro 2 TB"]]) await pickPart(page, trigger, model);
  await page.getByRole("button", { name: "Bilgisayarı kaydet" }).click();
  const builder = page.getByTestId("workshop-builder");
  await expect(builder.getByRole("alert")).toBeVisible();
  await expect(page.getByText("Kurulum kaydedildi.")).toHaveCount(0);
  // Profil sunucuda oluştu: liste ve Bilgisayar Bilgilerim dolar, ilk kurulum çağrısı ve boş durum görünmez.
  await expect(page.getByRole("button", { name: "Yarım kasa", pressed: true })).toBeVisible();
  await expect(page.getByTestId("workshop-first-run")).toHaveCount(0);
  await expect(page.getByTestId("workshop-summary")).toContainText("Ryzen 7 7800X3D");
  // Kaydedilemeyen depolama seçimi taslakta kalır; yeniden denemede yalnız o gider.
  await expect(page.getByTestId("workshop-slot-STORAGE")).toContainText("990 Pro 2 TB");
  await expect(page.getByText("Kaydedilmemiş değişiklikler var.")).toBeVisible();
  expect(calls.filter((call) => call.method === "POST" && call.path === "/profiles")).toHaveLength(1);
  await page.getByRole("button", { name: "Değişiklikleri kaydet" }).click();
  await expect(builder.getByRole("alert")).toBeVisible();
  expect(calls.filter((call) => call.method === "POST" && call.path === "/profiles")).toHaveLength(1);
  expect(calls.filter((call) => call.path.endsWith("/components")).map((call) => call.body.category)).toEqual(["MOTHERBOARD", "CPU", "RAM", "STORAGE", "STORAGE"]);
  await page.reload();
  await expect(page.getByRole("button", { name: "Yarım kasa", pressed: true })).toBeVisible();
  await expect(page.getByTestId("workshop-missing")).toBeVisible();
});

test("atölye: mevcut bilgisayarda kısmi kayıt sonrası kalan parça tekrar kaydedilebilir", async ({ page }) => {
  const calls = await installHardware(page, { workshop: true });
  let failed = false;
  await page.route(`**/api/v1/hardware/profiles/${profileId}/components`, (route) => {
    if (route.request().method() !== "POST" || failed) return route.fallback();
    failed = true;
    return route.fulfill({ status: 422, headers: cors(page), json: { code: "VALIDATION_FAILED" } });
  });
  await page.goto("/tr/profil/bilgisayarlarim");
  const builder = page.getByTestId("workshop-builder");
  await builder.getByLabel("Bilgisayar adı", { exact: true }).fill("Güncellenen bilgisayar");
  await pickPart(page, "Depolama seç", "990 Pro 2 TB");
  const save = builder.getByRole("button", { name: "Değişiklikleri kaydet", exact: true });
  await save.click();
  await expect(builder.getByRole("alert")).toBeVisible();
  await expect(builder.getByTestId("workshop-slot-STORAGE")).toContainText("990 Pro 2 TB");
  await save.click();
  await expect(page.getByTestId("workshop-info-STORAGE")).toContainText("990 Pro 2 TB");
  expect(calls.filter((call) => call.method === "PUT" && call.path === `/profiles/${profileId}`)).toHaveLength(1);
  expect(calls.find((call) => call.method === "POST" && call.path.endsWith("/components"))?.body).toMatchObject({ profileVersion: 1 });
});

test("atölye: kayıtlı bilgisayar geri yüklenir; ekran kartı ve kasa rengi düzenlenir, parça kaldırılır", async ({ page }) => {
  test.setTimeout(90_000);
  const problems = collectProblems(page);
  // Oturumda daha önce oynatılmış gibi: açılışta otomatik montaj yok, final görünüm gelir.
  await page.addInitScript((id) => sessionStorage.setItem(`ltz-workshop-played:${id}`, "1"), profileId);
  const calls = await installHardware(page, { workshop: true, seeded: true });
  await page.goto("/tr/profil/bilgisayarlarim");
  const stage = page.getByTestId("workshop-stage");
  await expect(page.getByRole("heading", { name: "Kurulumu düzenle" })).toBeVisible();
  await expect(stage).toHaveAttribute("data-case-color", "BLACK");
  await expect(stage).toHaveAttribute("data-gpu-vendor", "NVIDIA");
  await expect(page.getByTestId("workshop-missing")).toHaveCount(0);
  await expect(page.getByTestId("workshop-slot-GPU")).toContainText("GeForce RTX 4070 Super");
  await expect(page.getByTestId("workshop-info-RAM")).toContainText("Vengeance 32 GB");
  await expect(stage).toHaveAttribute("data-stage-mode", "3d", { timeout: 30_000 });
  await expect(stage).toHaveAttribute("data-assembly", "idle");
  await expect(page.getByTestId("workshop-status")).toHaveText("Kurulum hazır. Montajı başlatabilirsin.");

  await pickPart(page, "Ekran kartı değiştir", "Radeon RX 7800 XT");
  await pickColor(page, "Kırmızı");
  await expect(stage).toHaveAttribute("data-gpu-vendor", "AMD");
  await expect(stage).toHaveAttribute("data-case-color", "RED");
  await expect(page.getByText("Kaydedilmemiş değişiklikler var.")).toBeVisible();
  await page.getByRole("button", { name: "Değişiklikleri kaydet" }).click();
  await expect(page.getByText("Kurulum kaydedildi.")).toBeVisible();
  expect(calls.find((call) => call.method === "PUT" && call.path === `/profiles/${profileId}`)!.body).toEqual({ name: "Fixture computer", deviceType: "DESKTOP", caseColor: "RED", profileVersion: 0 });
  const gpu = calls.find((call) => call.method === "PUT" && call.path.includes("/components/"))!;
  expect(gpu.path.endsWith(seededComponents()[4].id)).toBe(true);
  expect(gpu.body).toMatchObject({ category: "GPU", productId: workshopParts[5].id, profileVersion: 1 });
  // Düzenleme kaydından sonra aynı sahne montajı baştan oynatır.
  await stage.scrollIntoViewIfNeeded();
  await expect(stage).toHaveAttribute("data-assembly", /playing|done/, { timeout: 15_000 });
  await expect(page.getByTestId("workshop-info-GPU")).toContainText("Radeon RX 7800 XT");
  // Düzenleme yenilemeden sonra da korunur.
  await page.reload();
  await expect(stage).toHaveAttribute("data-case-color", "RED");
  await expect(page.getByTestId("workshop-info-GPU")).toContainText("Radeon RX 7800 XT");
  await expect(page.getByTestId("workshop-summary")).toContainText("Kırmızı kasa");

  await page.getByTestId("workshop-summary").getByRole("button", { name: "Depolama kaldır" }).click();
  const dialog = page.getByRole("dialog", { name: "Parçayı kaldır" });
  await expect(dialog).toContainText("990 Pro 2 TB");
  await dialog.getByRole("button", { name: "Kaldır", exact: true }).click();
  await expect(page.getByTestId("workshop-missing")).toBeVisible();
  await expect(stage).toHaveAttribute("data-assembly", "incomplete");
  expect(calls.some((call) => call.method === "DELETE" && call.path.endsWith(seededComponents()[3].id))).toBe(true);
  expect(problems).toEqual([]);
});

for (const [width, theme, locale] of [[375, "light", "en"], [768, "dark", "tr"], [1440, "light", "en"]] as const) {
  test(`atölye hareket azaltma ${width} ${theme} ${locale}: animasyon oynamaz, final görünüm ve taşma yok`, async ({ page }) => {
    test.setTimeout(90_000);
    const problems = collectProblems(page);
    await page.emulateMedia({ reducedMotion: "reduce" });
    await page.setViewportSize({ width, height: 1000 });
    await page.addInitScript((value) => { localStorage.setItem("ltz-theme", value); localStorage.setItem("ltz-transition", "minimal"); }, theme);
    await installHardware(page, { workshop: true, seeded: true });
    await page.goto(locale === "tr" ? "/tr/profil/bilgisayarlarim" : "/en/profile/computers");
    const stage = page.getByTestId("workshop-stage");
    await expect(page.locator("html")).toHaveAttribute("data-theme", theme);
    await expect(page.getByRole("heading", { name: locale === "tr" ? "Bilgisayar Bilgilerim" : "My computer details" })).toBeVisible();
    await expect(stage).toHaveAttribute("data-stage-mode", /3d|image/, { timeout: 30_000 });
    await expect(page.getByTestId("workshop-status")).not.toHaveText(/yükleniyor|Loading/, { timeout: 30_000 });
    await expect(stage).not.toHaveAttribute("data-assembly", "playing");
    if (await stage.getAttribute("data-stage-mode") === "3d") {
      await expect(page.getByTestId("workshop-status")).toHaveText(locale === "tr" ? "Hareket azaltma açık; montaj animasyonsuz gösteriliyor." : "Reduced motion is on; the build is shown without animation.");
      await expect(page.getByRole("button", { name: locale === "tr" ? "Fanları çalıştır" : "Spin fans" })).toHaveCount(0);
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
    await page.screenshot({ path: `test-results/screens/workshop-${width}-${theme}-${locale}.png`, fullPage: true });
    expect(problems).toEqual([]);
  });
}

test("boş katalog, bilgisayar ve kampanya kayıtları örnek veriye dönüşmez", async ({ page }) => {
  await installHardware(page, { empty: true });
  for (const [path, heading] of [["/tr/donanimlar", "Bu seçimde donanım bulunamadı"], ["/tr/profil/bilgisayarlarim", "İlk bilgisayarını kur"], ["/tr/donanimlar/kampanyalar", "Henüz gönderi yok"]]) {
    await page.goto(path);
    await expect(page.getByRole("heading", { name: heading, exact: true })).toBeVisible();
    await expect(page.locator("main")).not.toContainText("Fixture");
  }
});

test("mobil filtre paneli diyalog değil satır içi açılır; kapanınca alanlar odak almaz, odak düğmede kalır", async ({ page }) => {
  await installHardware(page);
  await page.setViewportSize({ width: 375, height: 900 });
  await page.goto("/tr/donanimlar?category=CPU");
  const opener = page.getByRole("button", { name: "Filtreler", exact: true });
  const panel = page.locator("#catalog-filter-panel");
  await expect(panel).toBeHidden();
  await opener.focus();
  await page.keyboard.press("Enter");
  await expect(opener).toHaveAttribute("aria-expanded", "true");
  await expect(panel).toBeVisible();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await panel.getByRole("combobox", { name: "Marka", exact: true }).focus();
  await expect(panel.getByRole("combobox", { name: "Marka", exact: true })).toBeFocused();
  await opener.focus();
  await page.keyboard.press("Enter");
  await expect(opener).toHaveAttribute("aria-expanded", "false");
  await expect(panel).toBeHidden();
  await expect(panel).toHaveAttribute("inert", "");
  await expect(opener).toBeFocused();
  expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
});

test("yorum oluşturma, owner düzenleme/silme ve yabancı yorum raporu", async ({ page }) => {
  const calls = await installHardware(page);
  await page.goto(`/tr/donanimlar/${firstId}`);
  await page.getByRole("button", { name: "Deneyimini paylaş" }).click();
  await page.getByLabel("Deneyimin", { exact: true }).fill("My test experience");
  const stars = page.getByRole("slider", { name: "Puan" });
  await stars.focus();
  await page.keyboard.press("End");
  await expect(page.getByTestId("star-rating-text")).toHaveText("5 / 5");
  await page.keyboard.press("ArrowLeft");
  await expect(page.getByTestId("star-rating-text")).toHaveText("4,5 / 5");
  await page.getByRole("button", { name: "Kaydet", exact: true }).click();
  await expect(page.getByRole("dialog", { name: "Emin misiniz?" })).toBeVisible();
  await page.getByRole("button", { name: "Evet, kaydet" }).click();
  const own = page.getByRole("article").filter({ hasText: "My test experience" });
  await own.getByRole("button", { name: "Düzenle" }).click();
  await page.getByLabel("Deneyimin", { exact: true }).fill("Updated experience");
  await page.getByRole("button", { name: "Kaydet", exact: true }).click();
  await page.getByRole("button", { name: "Evet, kaydet" }).click();
  await expect(page.getByText("Updated experience", { exact: true })).toBeVisible();
  await page.getByRole("article").filter({ hasText: "Updated experience" }).getByRole("button", { name: "Sil", exact: true }).click();
  await page.getByRole("button", { name: "Silmeyi onayla" }).click();
  await expect(page.getByText("Updated experience", { exact: true })).not.toBeVisible();
  await expect(page.getByRole("article").filter({ hasText: "Fixture experience" })).toContainText("Fixture Oyuncu");
  await page.getByRole("article").filter({ hasText: "Fixture experience" }).getByRole("button", { name: "Raporla" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Raporla" }).click();
  await expect(page.getByRole("dialog")).toContainText("teslimi henüz doğrulanmadı");
  expect(calls.some((call) => call.path.endsWith("/reports") && call.body.reason === "SPAM")).toBe(true);
});

for (const status of [401, 403, 404, 429, 500, 503]) {
  test(`hata ${status}: özel veri ve oluşturma eylemi açılmaz`, async ({ page }) => {
    await installHardware(page, { status });
    await page.goto("/tr/profil/bilgisayarlarim");
    await expect(page.getByRole("alert").first()).toBeVisible();
    await expect(page.getByRole("button", { name: "Kuruluma başla" })).toHaveCount(0);
    await expect(page.getByTestId("workshop-builder")).toHaveCount(0);
    await expect(page.getByText("Fixture computer")).toHaveCount(0);
  });
}

test("kampanya kartı tam sayfa detaya açılır; kapakta yeşil/kırmızı oy verilir, altta yorum kutusu vardır", async ({ page }) => {
  const calls = await installHardware(page);
  await page.goto("/tr/donanimlar/kampanyalar");
  await page.getByRole("link", { name: "Fixture deal" }).click();
  await expect(page).toHaveURL(new RegExp(`/tr/donanimlar/kampanyalar/${secondId}$`));
  await expect(page.getByRole("dialog")).toHaveCount(0);
  const source = page.getByRole("link", { name: /sitesine git/ });
  await expect(source).toHaveAttribute("href", deal.sourceUrl);
  await expect(source).toHaveAttribute("rel", /nofollow ugc noopener noreferrer/);
  await expect(page.getByText(/kullanıcı beyanı/)).toHaveCount(0);
  const up = page.getByRole("button", { name: /^Yukarı oy/ });
  const down = page.getByRole("button", { name: /^Aşağı oy/ });
  await up.click();
  await expect(up).toHaveAttribute("aria-pressed", "true");
  await down.click();
  await expect(down).toHaveAttribute("aria-pressed", "true");
  await expect(up).toHaveAttribute("aria-pressed", "false");
  await expect(page.getByRole("region", { name: /Yorumlar/ }).getByRole("textbox")).toBeVisible();
  expect(calls.filter((call) => call.path === `/deal-posts/${secondId}/vote` && call.method === "PUT").map((call) => call.query)).toEqual(["?direction=UP", "?direction=DOWN"]);
  expect(calls.some((call) => call.path === `/deal-posts/${secondId}`)).toBe(true);
});

test("kampanya sayfalaması sıralamayı ve URL'yi korur", async ({ page }) => {
  const secondPage = { ...deal, id: firstId, title: "Second page deal" };
  await page.route("**/api/v1/hardware/deal-posts?*", (route) => {
    const url = new URL(route.request().url());
    const index = Number(url.searchParams.get("page"));
    return route.fulfill({
      json: { items: [index ? secondPage : deal], page: index, size: 12, totalElements: 13, totalPages: 2 },
      headers: { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" },
    });
  });
  await page.goto("/tr/donanimlar/kampanyalar?sort=POPULAR");
  await expect(page.getByRole("link", { name: deal.title })).toBeVisible();
  await page.getByRole("button", { name: "Sonraki", exact: true }).click();
  await expect(page).toHaveURL(/sort=POPULAR&page=1/);
  await expect(page.getByRole("link", { name: secondPage.title })).toBeVisible();
  await page.goBack();
  await expect(page.getByRole("link", { name: deal.title })).toBeVisible();
});

test("kampanya paylaş popup değil tam sayfadır; taslak yenilemede geri gelir, breadcrumb listeye döner", async ({ page }) => {
  await installHardware(page);
  await page.context().addCookies([{ name: "ltz_session", value: "1", url: new URL(test.info().project.use.baseURL!).origin }]);
  await page.route("**/api/v1/auth/me", (route) => route.fulfill({
    json: { accountId: profileId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" },
    headers: { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" },
  }));
  await page.goto("/tr/donanimlar/kampanyalar");
  await page.getByRole("link", { name: "Kampanya paylaş" }).click();
  await expect(page).toHaveURL(/\/tr\/donanimlar\/kampanyalar\/yeni$/);
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await page.locator('input[name="title"]').fill("Yarım kalan kampanya");
  await expect(page.getByText(/Taslak kaydedildi/)).toBeVisible();
  await page.reload();
  await expect(page.locator('input[name="title"]')).toHaveValue("Yarım kalan kampanya");
  await expect(page.getByText(/taslağın geri yüklendi/)).toBeVisible();
  await page.getByRole("button", { name: "Taslağı sil" }).click();
  await expect(page.locator('input[name="title"]')).toHaveValue("");
  await expect(page.getByText(/taslağın geri yüklendi/)).toHaveCount(0);
  await page.reload();
  await expect(page.locator('input[name="title"]')).toHaveValue("");
  await page.getByRole("navigation", { name: "İçerik yolu" }).getByRole("link", { name: "Kampanyalar" }).click();
  await expect(page).toHaveURL(/\/tr\/donanimlar\/kampanyalar$/);
});

test("bağlantı girilince boş alanlar dolar, yazılmış alan ezilmez", async ({ page }) => {
  const calls = await installHardware(page);
  await page.context().addCookies([{ name: "ltz_session", value: "1", url: new URL(test.info().project.use.baseURL!).origin }]);
  await page.route("**/api/v1/auth/me", (route) => route.fulfill({
    json: { accountId: profileId, roles: ["PLAYER"], authMethods: ["pwd"], accessTokenExpiresAt: "2030-01-01T00:00:00Z" },
    headers: { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" },
  }));
  await page.goto("/tr/donanimlar/kampanyalar/yeni");
  await page.locator('input[name="title"]').fill("Kendi başlığım");
  await page.locator('input[name="sourceUrl"]').fill("https://www.amazon.com.tr/urun");
  await page.locator('input[name="sourceUrl"]').blur();
  await expect(page.getByText(/bağlantıdan dolduruldu/)).toBeVisible();
  await expect(page.locator('textarea[name="body"]')).toHaveValue("Bağlantıdan gelen açıklama");
  await expect(page.locator('input[name="title"]')).toHaveValue("Kendi başlığım");
  expect(calls.filter((call) => call.path === "/deal-posts/link-preview" && call.method === "POST")).toHaveLength(1);
});

test("kampanya görseli aksarsa dosya değiştirilebilir ve paylaşım ikinci kez oluşturulmaz", async ({ page, baseURL }) => {
  await installHardware(page);
  await signInFixture(page, baseURL);
  let posts = 0;
  let uploads = 0;
  await page.route("**/api/v1/hardware/deal-posts", (route) => {
    if (route.request().method() !== "POST") return route.fallback();
    posts++;
    return route.fulfill({ status: 201, headers: cors(page), json: { ...deal, ...route.request().postDataJSON(), mine: true } });
  });
  await page.route(`**/api/v1/hardware/deal-posts/${secondId}/image`, (route) => {
    if (route.request().method() !== "PUT") return route.fallback();
    uploads++;
    return route.fulfill(uploads === 1
      ? { status: 503, headers: cors(page), json: { code: "UNAVAILABLE" } }
      : { headers: cors(page), json: { width: 1, height: 1, mimeType: "image/png", version: 0 } });
  });
  await page.goto("/tr/donanimlar/kampanyalar/yeni");
  const title = page.locator('input[name="title"]');
  const body = page.locator('textarea[name="body"]');
  const image = page.locator('input[type="file"]');
  await title.fill("Kampanya başlığı");
  await body.fill("Bu içerik kaydedildi ve görsel bekleniyor.");
  await image.setInputFiles({ name: "ilk.png", mimeType: "image/png", buffer: png });
  await page.getByRole("button", { name: "Paylaş", exact: true }).click();
  await page.getByRole("button", { name: "Evet, paylaş" }).click();
  await expect(page.getByText(/Kampanya kaydedildi ancak görsel işlenemedi/)).toBeVisible();
  await image.setInputFiles({ name: "yedek.png", mimeType: "image/png", buffer: png });
  await expect(title).toBeDisabled();
  await expect(body).toBeDisabled();
  await expect(page.getByRole("button", { name: "Görselsiz devam et" })).toBeEnabled();
  await page.getByRole("button", { name: "Görseli yeniden dene" }).click();
  await expect(page).toHaveURL(/\/tr\/donanimlar\/kampanyalar$/);
  expect([posts, uploads]).toEqual([1, 2]);
});

test("kampanya görseli oturum yenilemesinden sonra sayfayı yenilemeden açılır", async ({ page, baseURL }) => {
  await installHardware(page);
  await signInFixture(page, baseURL);
  let refreshed = false;
  const image = { width: 1, height: 1, mimeType: "image/png", version: 1 };
  await page.route(`**/api/v1/hardware/deal-posts/${secondId}`, (route) => route.fulfill({ headers: cors(page), json: { ...deal, image } }));
  await page.route("**/api/v1/auth/session/refresh", (route) => {
    refreshed = true;
    return route.fulfill({ status: 204, headers: cors(page) });
  });
  await page.route(`**/api/v1/hardware/deal-posts/${secondId}/image?*`, (route) => route.fulfill(refreshed
    ? { contentType: "image/png", headers: cors(page), body: png }
    : { status: 401, headers: cors(page) }));
  await page.goto(`/tr/donanimlar/kampanyalar/${secondId}`);
  const picture = page.getByRole("img", { name: deal.title });
  await expect.poll(() => picture.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(1);
  expect(refreshed).toBe(true);
});

test("kampanya düzenlemede görsel kaldırılamazsa mevcut görselle detaya dönülür", async ({ page, baseURL }) => {
  await installHardware(page);
  await signInFixture(page, baseURL);
  const existing = { ...deal, mine: true, image: { width: 1, height: 1, mimeType: "image/png", version: 1 } };
  await page.route(`**/api/v1/hardware/deal-posts/${secondId}`, (route) => route.fulfill({ headers: cors(page), json: existing }));
  await page.route(new RegExp(`/deal-posts/${secondId}/image(?:\\?.*)?$`), (route) => route.fulfill(route.request().method() === "DELETE"
    ? { status: 503, headers: cors(page), json: { code: "UNAVAILABLE" } }
    : { contentType: "image/png", headers: cors(page), body: png }));
  await page.goto(`/tr/donanimlar/kampanyalar/${secondId}/duzenle`);
  await page.getByRole("button", { name: "Görseli kaldır" }).click();
  await page.getByRole("button", { name: "Kaydet", exact: true }).click();
  await expect(page.getByText(/Görsel işlemini yeniden deneyebilir/)).toBeVisible();
  await page.getByRole("button", { name: "Kampanyaya dön" }).click();
  await expect(page).toHaveURL(new RegExp(`/tr/donanimlar/kampanyalar/${secondId}$`));
  await expect(page.getByRole("img", { name: deal.title })).toBeVisible();
});

test("misafir kampanya formunu açamaz ve giriş bağlantısı filtreli sayfaya döner", async ({ page }) => {
  await installHardware(page, { status: 401 });
  await page.goto("/tr/donanimlar/kampanyalar?sort=POPULAR");
  const error = page.getByRole("main").getByRole("alert");
  await expect(error).toContainText("Oturum gerekli");
  await expect(page.getByRole("link", { name: "Kampanya paylaş" })).toHaveCount(0);
  await error.getByRole("link", { name: "Giriş yap" }).click();
  await expect(page).toHaveURL(/\/tr\/giris\?/);
  expect(new URL(page.url()).searchParams.get("next")).toBe("/tr/donanimlar/kampanyalar?sort=POPULAR");
  await page.goto("/tr/donanimlar/kampanyalar/yeni");
  await expect(page).toHaveURL(/\/tr\/giris\?/);
  expect(new URL(page.url()).searchParams.get("next")).toBe("/tr/donanimlar/kampanyalar/yeni");
  await expect(page.locator('input[name="title"]')).toHaveCount(0);
});

test.describe("kampanya bitiş saati", () => {
  test.use({ timezoneId: "Europe/Istanbul" });

  test("yerel saat gösterilir ve değişmeyen bitiş anı korunur", async ({ page }) => {
    await installHardware(page);
    const endsAt = "2027-01-02T15:00:30.000Z";
    const existing = { ...deal, mine: true, endsAt };
    await page.route(`**/api/v1/hardware/deal-posts/${deal.id}`, (route) => route.fulfill({
      json: existing, headers: { "Access-Control-Allow-Origin": new URL(page.url()).origin, "Access-Control-Allow-Credentials": "true" },
    }));
    for (const [hour, expected] of [["", endsAt], ["19", "2027-01-02T16:00:00.000Z"]]) {
      await page.goto(`/tr/donanimlar/kampanyalar/${deal.id}/duzenle`);
      await expect(page.locator('input[name="endsAt"]')).toHaveValue("2027-01-02T18:00");
      if (hour) {
        await page.getByRole("combobox", { name: "Saat", exact: true }).click();
        await page.getByRole("option", { name: hour, exact: true }).click();
      }
      const write = page.waitForRequest((request) => request.method() === "PUT" && request.url().endsWith(`/deal-posts/${deal.id}`));
      await page.getByRole("button", { name: "Kaydet", exact: true }).click();
      expect((await write).postDataJSON().endsAt).toBe(expected);
    }
  });
});

for (const width of [375, 768, 1440]) for (const theme of ["dark", "light"]) for (const locale of ["tr", "en"]) {
  test(`Hardware görsel QA ${width} ${theme} ${locale}`, async ({ page }) => {
    const errors: string[] = [];
    page.on("pageerror", (error) => errors.push(error.message));
    await installHardware(page);
    await page.setViewportSize({ width, height: 1000 });
    await page.addInitScript((value) => { localStorage.setItem("ltz-theme", value); localStorage.setItem("ltz-transition", "minimal"); }, theme);
    const paths = locale === "tr" ? ["/tr/donanimlar", `/tr/donanimlar/${firstId}`, "/tr/profil/bilgisayarlarim", "/tr/donanimlar/kampanyalar"] : ["/en/hardware", `/en/hardware/${firstId}`, "/en/profile/computers", "/en/hardware/campaigns"];
    for (const [index, path] of paths.entries()) {
      await page.goto(path);
      await expect(page.locator("main h1")).toBeVisible();
      await expect(page.getByRole("status").filter({ hasText: /yükleniyor|Loading/ })).toHaveCount(0);
      await expect(page.locator("html")).toHaveAttribute("data-theme", theme);
      expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
      await page.screenshot({ path: `test-results/screens/hardware-${index}-${width}-${theme}-${locale}.png`, fullPage: true });
    }
    expect(errors).toEqual([]);
  });
}

// WCAG 1.4.10: 320 CSS px genişlikte Hardware ekranları yatay kaydırma olmadan yeniden akar.
test.describe("320px yeniden akış", () => {
  test.use({ viewport: { width: 320, height: 800 } });
  const overflow = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - innerWidth);

  test("katalog, ürün detayı, karşılaştırma, kampanyalar ve kampanya detayı yatay taşmaz", async ({ page }) => {
    await page.addInitScript(() => localStorage.setItem("ltz-transition", "minimal"));
    await installHardware(page);
    for (const [path, ready] of [
      ["/tr/donanimlar?category=CPU", "Fixture CPU 1"],
      [`/tr/donanimlar/${firstId}`, "Fixture CPU 1"],
      [`/tr/donanimlar/karsilastir?ids=${firstId},${secondId}`, "Fixture CPU 2"],
      ["/tr/donanimlar/kampanyalar", "Fixture deal"],
      [`/tr/donanimlar/kampanyalar/${secondId}`, "Fixture deal"],
    ] as const) {
      await page.goto(path);
      await expect(page.locator("main").getByText(ready, { exact: true }).first()).toBeVisible();
      expect(await overflow(page), path).toBeLessThanOrEqual(0);
    }
  });

  test("kategori şeridi tarayıcı kaydırma çubuğunu kullanır; Tab ile odaklanan kategori tam görünür", async ({ page }) => {
    await installHardware(page);
    await page.goto("/tr/donanimlar");
    const strip = page.getByRole("navigation", { name: "Donanım kategorileri" });
    // Chromium'da scrollbar-width verilirse ::-webkit-scrollbar LTZ stili yok sayılır; bu yüzden değer auto kalır.
    expect(await strip.evaluate((element) => getComputedStyle(element).scrollbarWidth)).toBe("auto");
    const buttons = strip.getByRole("button");
    await buttons.first().focus();
    for (let index = 0; index < await buttons.count(); index++) {
      await expect(buttons.nth(index)).toBeFocused();
      const visible = await buttons.nth(index).evaluate((button) => {
        const box = button.getBoundingClientRect(); const frame = button.parentElement!.getBoundingClientRect();
        return box.left >= frame.left - 1 && box.right <= frame.right + 1;
      });
      expect(visible, `kategori ${index}`).toBe(true);
      await page.keyboard.press("Tab");
    }
    expect(await overflow(page)).toBeLessThanOrEqual(0);
  });

  test("filtre paneli Escape ile kapanır ve odak Filtreler düğmesine döner", async ({ page }) => {
    await installHardware(page);
    await page.goto("/tr/donanimlar?category=CPU");
    const opener = page.locator('button[aria-controls="catalog-filter-panel"]');
    const panel = page.locator("#catalog-filter-panel");
    await opener.click();
    await expect(panel).toBeVisible();
    const brand = panel.getByRole("combobox", { name: "Marka", exact: true });
    await brand.focus();
    await page.keyboard.press("Escape");
    await expect(opener).toHaveAttribute("aria-expanded", "false");
    await expect(panel).toBeHidden();
    await expect(opener).toBeFocused();
    expect(await overflow(page)).toBeLessThanOrEqual(0);
  });

  test("Bilgisayarlarım: sahne etiketleri ve ipucu 3B modelin üstüne binmez, sayfa taşmaz", async ({ page }) => {
    test.setTimeout(90_000);
    await page.emulateMedia({ reducedMotion: "reduce" });
    await page.addInitScript(() => localStorage.setItem("ltz-transition", "minimal"));
    await installHardware(page, { workshop: true, seeded: true });
    await page.goto("/tr/profil/bilgisayarlarim");
    const stage = page.getByTestId("workshop-stage");
    await expect(stage).toHaveAttribute("data-stage-mode", /3d|image/, { timeout: 30_000 });
    const layout = await stage.evaluate((element) => {
      const rect = (selector: string) => { const node = element.querySelector(selector); return node ? node.getBoundingClientRect() : null; };
      const model = element.dataset.stageMode === "3d" ? rect(".workshopStage__canvas") : rect(".workshopStage__poster");
      return { chips: rect(".workshopStage__chips"), model, hint: rect(".workshopStage__hint"), stage: element.getBoundingClientRect() };
    });
    expect(layout.model!.height).toBeGreaterThan(150);
    expect(layout.chips!.bottom).toBeLessThanOrEqual(layout.model!.top + 1);
    if (layout.hint) expect(layout.hint.top).toBeGreaterThanOrEqual(layout.model!.bottom - 1);
    expect(layout.model!.right).toBeLessThanOrEqual(layout.stage.right + 1);
    expect(await overflow(page)).toBeLessThanOrEqual(0);
  });
});
