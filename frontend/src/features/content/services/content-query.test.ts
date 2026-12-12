import { describe, expect, it } from "vitest";
import { EMPTY_FILTERS, feedQuery, filtersToSearch, hasActiveFilters, parseFilters, periodStart } from "./content-query";

const GAME = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const params = (value: Record<string, string>) => new URLSearchParams(value);

describe("akış filtreleri", () => {
  it("URL'deki geçersiz değerleri yok sayar", () => {
    expect(parseFilters(params({ q: "a", type: "SPAM", category: "x; drop", game: "1", period: "decade", event: "nope", campaign: "SOON" }))).toEqual(EMPTY_FILTERS);
  });

  it("geçerli değerleri okur ve aynı biçimde geri yazar", () => {
    const filters = parseFilters(params({ q: "patch", type: "NEWS", category: "CAMPAIGN", game: GAME, period: "week", campaign: "ACTIVE" }));
    expect(filters).toMatchObject({ q: "patch", type: "NEWS", category: "CAMPAIGN", gameId: GAME, period: "week", campaignStatus: "ACTIVE" });
    expect(filtersToSearch(filters)).toEqual({ q: "patch", type: "NEWS", category: "CAMPAIGN", game: GAME, period: "week", campaign: "ACTIVE" });
    expect(hasActiveFilters(filters)).toBe(true);
    expect(hasActiveFilters(EMPTY_FILTERS)).toBe(false);
  });

  it("kampanya durumu yalnız kampanya kategorisinde yazılır", () => {
    expect(filtersToSearch({ ...EMPTY_FILTERS, category: "PATCH", campaignStatus: "ACTIVE" })).toEqual({ category: "PATCH" });
  });

  it("tarih başlangıcı saat başına yuvarlanır (sayfalar arasında kaymaz)", () => {
    const now = new Date("2026-12-11T10:47:12Z");
    expect(periodStart("day", now)).toBe("2026-12-10T10:00:00.000Z");
    expect(periodStart("", now)).toBeNull();
  });

  it("API sorgusu: dil, sınır, imleç ve sabit bölüm filtresi", () => {
    const query = feedQuery({ ...EMPTY_FILTERS, q: " oyun ", type: "NEWS", gameId: GAME }, "en", { cursor: "abc", type: "ANNOUNCEMENT", featured: true, limit: 3 });
    expect(Object.fromEntries(query)).toEqual({ locale: "en", limit: "3", q: "oyun", type: "ANNOUNCEMENT", gameId: GAME, featured: "true", cursor: "abc" });
  });
});
