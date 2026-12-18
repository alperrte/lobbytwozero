import { afterEach, describe, expect, it, vi } from "vitest";
import { csrfHeader, dealImageUrl, hardwareApi, queryString } from "./hardware-api";

afterEach(() => { vi.unstubAllGlobals(); document.cookie = "XSRF-TOKEN=; max-age=0; path=/"; });
describe("Hardware HTTP sözleşmeleri", () => {
  it("GET filtrelerini Gateway'e no-store, cookie ve iptal sinyaliyle gönderir", async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ items: [] })));
    vi.stubGlobal("fetch", fetch);
    const controller = new AbortController();
    await hardwareApi.products(queryString({ category: "CPU", q: "model & 2", page: 3, brand: "" }), controller.signal);
    const [url, options] = fetch.mock.calls[0];
    expect(url).toContain("/api/v1/hardware/catalog/products?category=CPU&q=model+%26+2&page=3");
    expect(options).toMatchObject({ cache: "no-store", credentials: "include" });
    controller.abort(); expect(options.signal.aborted).toBe(true);
  });
  it("kendi değerlendirmelerimi sayfa/boyutla ister; ürün özeti ve yazar kimliği yanıttan olduğu gibi gelir", async () => {
    const item = { id: "r1", productId: "p1", authorId: "u1", body: "İyi", rating: 4, status: "VISIBLE", version: 1, ownedByActor: true, createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-01T10:00:00Z", product: { productName: "RTX 5070", brandName: "Nvidia", category: "GPU" } };
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ items: [item], page: 2, size: 10, totalElements: 21, totalPages: 3 })));
    vi.stubGlobal("fetch", fetch);
    const page = await hardwareApi.myReviews(2);
    expect(String(fetch.mock.calls[0][0])).toContain("/api/v1/hardware/reviews/mine?page=2&size=10");
    expect(fetch.mock.calls[0][1]).toMatchObject({ cache: "no-store", credentials: "include" });
    expect(page.items[0]).toMatchObject({ authorId: "u1", product: { productName: "RTX 5070", brandName: "Nvidia", category: "GPU" } });
  });
  it("facet seçeneklerini kategoriyle ister; kategori yoksa yalnız üretici listesini döndürür", async () => {
    const fetch = vi.fn().mockResolvedValueOnce(new Response(JSON.stringify({ category: "RAM", facets: { casLatency: [{ value: "30", label: "30", count: 2 }] } })))
      .mockResolvedValueOnce(new Response(JSON.stringify({ items: [{ id: "b1", name: "Maker", status: "ACTIVE", version: 0 }], page: 0, size: 100, totalElements: 1, totalPages: 1 })));
    vi.stubGlobal("fetch", fetch);
    expect(await hardwareApi.filterOptions("RAM")).toEqual({ casLatency: [{ value: "30", label: "30", count: 2 }] });
    expect(fetch.mock.calls[0][0]).toContain("/api/v1/hardware/catalog/facets?category=RAM");
    expect(await hardwareApi.filterOptions(undefined)).toEqual({ brandId: [{ value: "b1", label: "Maker", count: 0 }] });
    expect(fetch.mock.calls[1][0]).toContain("/api/v1/hardware/catalog/brands?page=0&size=100");
  });
  it.each([
    ["createProfile", () => hardwareApi.createProfile({ name: "Test PC", deviceType: "DESKTOP" }), "/profiles", "POST", { name: "Test PC", deviceType: "DESKTOP" }],
    ["updateProfile", () => hardwareApi.updateProfile("pc", { name: "New", deviceType: "LAPTOP", profileVersion: 7 }), "/profiles/pc", "PUT", { name: "New", deviceType: "LAPTOP", profileVersion: 7 }],
    ["deleteProfile", () => hardwareApi.deleteProfile({ id: "pc", version: 7 } as Parameters<typeof hardwareApi.deleteProfile>[0]), "/profiles/pc?profileVersion=7", "DELETE", undefined],
    ["saveComponent", () => hardwareApi.saveComponent("pc", { profileVersion: 8, category: "GPU", quantity: 1, productId: "product" }, "part"), "/profiles/pc/components/part", "PUT", { profileVersion: 8, category: "GPU", quantity: 1, productId: "product" }],
    ["deleteComponent", () => hardwareApi.deleteComponent("pc", "part", 9), "/profiles/pc/components/part?profileVersion=9", "DELETE", undefined],
    ["compareProducts", () => hardwareApi.compareProducts("a", "b"), "/comparisons/catalog-products", "POST", { leftId: "a", rightId: "b" }],
    ["comparisonInsights", () => hardwareApi.comparisonInsights(["a", "b"]), "/comparisons/catalog-products/insights", "POST", { productIds: ["a", "b"] }],
    ["compareProfiles", () => hardwareApi.compareProfiles("a", "b"), "/comparisons/profiles", "POST", { leftId: "a", rightId: "b" }],
    ["compareComponents", () => hardwareApi.compareComponents("pc", "a", "b"), "/comparisons/components", "POST", { left: { profileId: "pc", componentId: "a" }, right: { profileId: "pc", componentId: "b" } }],
    ["createReview", () => hardwareApi.saveReview("p", { body: "Experience", rating: null }), "/catalog/products/p/reviews", "POST", { body: "Experience", rating: null }],
    ["updateReview", () => hardwareApi.saveReview("p", { body: "Updated", rating: 4, reviewVersion: 3 }, "r"), "/reviews/r", "PUT", { body: "Updated", rating: 4, reviewVersion: 3 }],
    ["reportReview", () => hardwareApi.reportReview("r", { reason: "SPAM" }), "/reviews/r/reports", "POST", { reason: "SPAM" }],
    ["createDealPost", () => hardwareApi.createDealPost({ category: "GAMES", title: "Deal", body: "Body text 10" }), "/deal-posts", "POST", { category: "GAMES", title: "Deal", body: "Body text 10" }],
    ["updateDealPost", () => hardwareApi.updateDealPost("d", { category: "GAMES", title: "Deal", body: "Body text 10", postVersion: 2 }), "/deal-posts/d", "PUT", { category: "GAMES", title: "Deal", body: "Body text 10", postVersion: 2 }],
    ["deleteDealPost", () => hardwareApi.deleteDealPost({ id: "d", version: 4 } as Parameters<typeof hardwareApi.deleteDealPost>[0]), "/deal-posts/d?postVersion=4", "DELETE", undefined],
    ["voteDealPost", () => hardwareApi.voteDealPost("d", "DOWN"), "/deal-posts/d/vote?direction=DOWN", "PUT", undefined],
    ["dealLinkPreview", () => hardwareApi.dealLinkPreview("https://shop.example/x"), "/deal-posts/link-preview", "POST", { url: "https://shop.example/x" }],
    ["unvoteDealPost", () => hardwareApi.unvoteDealPost("d"), "/deal-posts/d/vote", "DELETE", undefined],
    ["createDealComment", () => hardwareApi.createDealComment("d", { body: "Hi", parentId: "c" }), "/deal-posts/d/comments", "POST", { body: "Hi", parentId: "c" }],
    ["deleteDealComment", () => hardwareApi.deleteDealComment("d", { id: "c", version: 1 } as Parameters<typeof hardwareApi.deleteDealComment>[1]), "/deal-posts/d/comments/c?commentVersion=1", "DELETE", undefined],
    ["reportDealPost", () => hardwareApi.reportDealPost("d", { reason: "EXPIRED" }), "/deal-posts/d/reports", "POST", { reason: "EXPIRED" }],
    ["reportDealComment", () => hardwareApi.reportDealComment("d", "c", { reason: "SPAM" }), "/deal-posts/d/comments/c/reports", "POST", { reason: "SPAM" }]
  ] as const)("%s doğru method/body/version/CSRF kullanır", async (_name, action, path, method, body) => {
    document.cookie = "XSRF-TOKEN=test-csrf; path=/";
    const fetch = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetch); await action();
    expect(fetch.mock.calls[0][0]).toContain(`/api/v1/hardware${path}`);
    expect(fetch.mock.calls[0][1]).toMatchObject({ method, headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": "test-csrf" } });
    expect(fetch.mock.calls[0][1].body).toBe(body === undefined ? undefined : JSON.stringify(body));
  });
  it("görsel yükleme çok parçalı gövde gönderir, Content-Type'ı tarayıcıya bırakır ve CSRF ekler", async () => {
    document.cookie = "XSRF-TOKEN=test-csrf; path=/";
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ width: 10, height: 8, mimeType: "image/png", version: 1 })));
    vi.stubGlobal("fetch", fetch);
    const file = new File([new Uint8Array([1, 2, 3])], "a.png", { type: "image/png" });
    await hardwareApi.putDealImage("d", file);
    const [url, options] = fetch.mock.calls[0];
    expect(url).toContain("/api/v1/hardware/deal-posts/d/image");
    expect(options).toMatchObject({ method: "PUT", headers: { "X-XSRF-TOKEN": "test-csrf" } });
    expect(options.headers).not.toHaveProperty("Content-Type");
    expect(options.body).toBeInstanceOf(FormData);
    expect((options.body as FormData).get("file")).toBeInstanceOf(File);
  });
  it("görsel silme DELETE ile gider; adres sürüm parametresini önbellek anahtarı yapar", async () => {
    document.cookie = "XSRF-TOKEN=test-csrf; path=/";
    const fetch = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetch);
    await hardwareApi.deleteDealImage("d");
    expect(fetch.mock.calls[0][0]).toContain("/api/v1/hardware/deal-posts/d/image");
    expect(fetch.mock.calls[0][1]).toMatchObject({ method: "DELETE" });
    expect(dealImageUrl({ id: "d", image: { width: 1, height: 1, mimeType: "image/png", version: 3 } })).toContain("/deal-posts/d/image?v=3");
    expect(dealImageUrl({ id: "d", image: null })).toBeUndefined();
  });
  it("CSRF çerezi yoksa yazmadan önce /auth/csrf çağrılır ve yazma isteği belirteçle gider", async () => {
    const fetch = vi.fn().mockImplementation(async (url: string) => {
      if (url.endsWith("/api/v1/auth/csrf")) { document.cookie = "XSRF-TOKEN=fresh-csrf; path=/"; return new Response(null, { status: 204 }); }
      return new Response(JSON.stringify({ id: "r1" }), { status: 201 });
    });
    vi.stubGlobal("fetch", fetch);
    await hardwareApi.saveReview("p", { body: "Experience", rating: 4 });
    expect(fetch.mock.calls.map(([url]) => String(url).replace(/^.*\/api\/v1/, ""))).toEqual(["/auth/csrf", "/hardware/catalog/products/p/reviews"]);
    expect(fetch.mock.calls[1][1]).toMatchObject({ method: "POST", headers: { "X-XSRF-TOKEN": "fresh-csrf" } });
  });
  it("CSRF_TOKEN_INVALID (403) dönerse çerez yenilenir ve istek bir kez tekrarlanır", async () => {
    document.cookie = "XSRF-TOKEN=stale; path=/";
    let writes = 0;
    const fetch = vi.fn().mockImplementation(async (url: string) => {
      if (url.endsWith("/api/v1/auth/csrf")) { document.cookie = "XSRF-TOKEN=renewed; path=/"; return new Response(null, { status: 204 }); }
      writes += 1;
      return writes === 1 ? new Response(JSON.stringify({ code: "CSRF_TOKEN_INVALID" }), { status: 403 }) : new Response(JSON.stringify({ id: "r1" }), { status: 201 });
    });
    vi.stubGlobal("fetch", fetch);
    await expect(hardwareApi.saveReview("p", { body: "Experience", rating: 5 })).resolves.toEqual({ id: "r1" });
    expect(writes).toBe(2);
    expect(fetch.mock.calls.at(-1)?.[1]).toMatchObject({ headers: { "X-XSRF-TOKEN": "renewed" } });
  });
  it("başka 403 nedenlerinde istek tekrarlanmaz ve hata olduğu gibi döner", async () => {
    document.cookie = "XSRF-TOKEN=ok; path=/";
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ code: "ACCESS_DENIED" }), { status: 403 }));
    vi.stubGlobal("fetch", fetch);
    await expect(hardwareApi.saveReview("p", { body: "Experience", rating: 5 })).rejects.toMatchObject({ status: 403, code: "ACCESS_DENIED" });
    expect(fetch).toHaveBeenCalledTimes(1);
  });
  it("CSRF yalnız izinli çerez adlarından okunur; token yoksa uydurulmaz", () => {
    expect(csrfHeader("ltz_access=private; XSRF-TOKEN=hello%3Dworld")).toEqual({ "X-XSRF-TOKEN": "hello=world" });
    expect(csrfHeader("XSRF-TOKEN=%XX")).toEqual({});
    expect(csrfHeader("access_token=secret")).toEqual({});
    expect(csrfHeader("XSRF-TOKEN=dev; __Host-XSRF-TOKEN=prod")).toEqual({ "X-XSRF-TOKEN": "prod" });
  });
  it("hata statüsü ve güvenli ProblemDetail code korunur, iç hata metni gösterilmez", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(JSON.stringify({ code: "DATA_CONFLICT", detail: "Internal SQL text" }), { status: 409 })));
    await expect(hardwareApi.profile("pc", 0)).rejects.toMatchObject({ status: 409, problem: { code: "DATA_CONFLICT" } });
  });
});

describe("allBrands", () => {
  it("tüm marka sayfalarını birleştirir ve sayfa sayısını beşle sınırlar", async () => {
    const page = (index: number, totalPages: number) => new Response(JSON.stringify({ items: [{ id: `b${index}`, name: `Marka ${index}`, status: "ACTIVE", version: 0 }], page: index, size: 100, totalPages, totalElements: totalPages }));
    const fetch = vi.fn().mockImplementation((url: string) => Promise.resolve(page(Number(new URL(url, "http://x").searchParams.get("page")), 9)));
    vi.stubGlobal("fetch", fetch);
    const brands = await hardwareApi.allBrands();
    expect(brands.map((brand) => brand.id)).toEqual(["b0", "b1", "b2", "b3", "b4"]);
    expect(fetch).toHaveBeenCalledTimes(5);
    expect(fetch.mock.calls[0][0]).toContain("/catalog/brands?page=0&size=100");
  });
  it("tek sayfada ek istek atmaz", async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ items: [], page: 0, size: 100, totalPages: 1, totalElements: 0 })));
    vi.stubGlobal("fetch", fetch);
    await hardwareApi.allBrands();
    expect(fetch).toHaveBeenCalledTimes(1);
  });
});
