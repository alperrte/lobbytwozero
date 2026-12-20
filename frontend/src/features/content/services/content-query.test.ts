import { describe, expect, it } from "vitest";
import { EMPTY_FILTERS, MAX_FILTER_CATEGORIES, feedQuery, filtersToSearch, hasActiveFilters, parseFilters, periodStart } from "./content-query";

const GAME = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const OTHER_GAME = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e66";
const params = (value: Record<string, string> | Array<[string, string]>) => new URLSearchParams(value);

describe("akış filtreleri", () => {
  it("URL'deki geçersiz değerleri yok sayar", () => {
    expect(parseFilters(params({ q: "a", categories: "x; drop,lower", game: "1", period: "decade", event: "nope" }))).toEqual(EMPTY_FILTERS);
  });

  it("geçerli değerleri okur ve aynı biçimde geri yazar (kategoriler sıralı, virgülle)", () => {
    const filters = parseFilters(params({ q: "patch", categories: "RPG,PC,RPG", game: GAME, period: "week" }));
    expect(filters).toEqual({ q: "patch", categories: ["RPG", "PC"], gameId: GAME, period: "week", eventId: "" });
    expect(filtersToSearch(filters)).toEqual({ q: "patch", categories: "PC,RPG", game: GAME, period: "week" });
    expect(hasActiveFilters(filters)).toBe(true);
    expect(hasActiveFilters(EMPTY_FILTERS)).toBe(false);
  });

  it("çoklu kategori: tekrarlı parametre ve eski tek `category` bağlantısı birlikte okunur, sınır uygulanır", () => {
    expect(parseFilters(params([["categories", "PC"], ["categories", "ACTION"], ["category", "PATCH"]])).categories).toEqual(["PC", "ACTION", "PATCH"]);
    const many = Array.from({ length: 14 }, (_, index) => `C${index}`).join(",");
    expect(parseFilters(params({ categories: many })).categories).toHaveLength(MAX_FILTER_CATEGORIES);
  });

  it("\"Tüm Zamanlar\" (boş dönem) adrese yazılmaz", () => {
    expect(filtersToSearch({ ...EMPTY_FILTERS, period: "" })).toEqual({});
  });

  it("tarih başlangıcı saat başına yuvarlanır (sayfalar arasında kaymaz)", () => {
    const now = new Date("2026-12-11T10:47:12Z");
    expect(periodStart("day", now)).toBe("2026-12-10T10:00:00.000Z");
    expect(periodStart("", now)).toBeNull();
  });

  it("API sorgusu: dil, sınır, imleç, çoklu kategori ve oyun adı eşleşmeleri", () => {
    const query = feedQuery({ ...EMPTY_FILTERS, q: " elden ring ", categories: ["RPG", "PC"], gameId: GAME }, "en", {
      cursor: "abc",
      limit: 3,
      matchGameIds: [OTHER_GAME, GAME, OTHER_GAME, "not-a-uuid"]
    });
    expect(query.get("locale")).toBe("en");
    expect(query.get("limit")).toBe("3");
    expect(query.get("q")).toBe("elden ring");
    expect(query.getAll("categories")).toEqual(["PC", "RPG"]);
    expect(query.get("gameId")).toBe(GAME);
    expect(query.getAll("matchGameIds")).toEqual([OTHER_GAME, GAME].sort());
    expect(query.get("cursor")).toBe("abc");
    expect(query.has("type")).toBe(false);
  });

  it("arama yokken oyun adı eşleşmesi gönderilmez", () => {
    expect(feedQuery(EMPTY_FILTERS, "tr", { matchGameIds: [GAME] }).has("matchGameIds")).toBe(false);
  });
});
