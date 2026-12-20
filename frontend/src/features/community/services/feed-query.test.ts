import { describe, expect, it } from "vitest";
import { emptyFilters } from "../types/community.types";
import { feedFiltersFromParams, feedQuery, feedScopeFromParams, lastVisitedList, rememberLastList } from "./feed-query";
import { forumListQuery } from "./community-api";
import { buildPostQuery } from "./post-query";

const params = (query: string) => {
  const search = new URLSearchParams(query);
  return (key: string) => search.get(key);
};

describe("akış adres durumu", () => {
  it("kapsam yalnız 'following' değeriyle FOLLOWING olur; diğer her değer ALL'dur", () => {
    expect(feedScopeFromParams(params("scope=following"))).toBe("FOLLOWING");
    expect(feedScopeFromParams(params("scope=FOLLOWING"))).toBe("ALL");
    expect(feedScopeFromParams(params(""))).toBe("ALL");
  });

  it("süzgeçler ve popüler sıralama adresten okunur; geçersiz değerler varsayılana düşer", () => {
    expect(feedFiltersFromParams(params("q=rehber&sort=popular&category=GUIDE&game=degil"))).toEqual({
      ...emptyFilters,
      q: "rehber",
      category: "GUIDE",
      sort: "POPULAR"
    });
    expect(feedFiltersFromParams(params("sort=oldest")).sort).toBe("OLDEST");
    expect(feedFiltersFromParams(params("sort=BEST")).sort).toBe("NEWEST");
  });

  it("çoklu sıralama adreste virgüllü öncelik sırasıyla tutulur; bilinmeyen, tekrarlanan ve zıt yön atılır", () => {
    expect(feedFiltersFromParams(params("sort=liked,reposted"))).toMatchObject({ sort: "MOST_LIKED", thenBy: ["MOST_REPOSTED"] });
    expect(feedFiltersFromParams(params("sort=reposted,bogus,reposted,oldest,newest"))).toMatchObject({
      sort: "MOST_REPOSTED",
      thenBy: ["OLDEST"]
    });
    expect(feedFiltersFromParams(params("sort=newest")).thenBy).toBeUndefined();
    const query = feedQuery("ALL", { ...emptyFilters, sort: "MOST_LIKED", thenBy: ["MOST_REPOSTED", "OLDEST"] });
    expect(query).toEqual({ sort: "liked,reposted,oldest" });
    expect(feedFiltersFromParams(params(new URLSearchParams(query).toString()))).toMatchObject({
      sort: "MOST_LIKED",
      thenBy: ["MOST_REPOSTED", "OLDEST"]
    });
  });

  it("adres sorgusu varsayılanları yazmaz; kapsam ve süzgeçler gidiş-dönüşte korunur", () => {
    expect(feedQuery("ALL", emptyFilters)).toEqual({});
    const query = feedQuery("FOLLOWING", { ...emptyFilters, q: "boss", sort: "POPULAR" });
    expect(query).toEqual({ scope: "following", q: "boss", sort: "popular" });
    const get = params(new URLSearchParams(query).toString());
    expect(feedScopeFromParams(get)).toBe("FOLLOWING");
    expect(feedFiltersFromParams(get)).toEqual({ ...emptyFilters, q: "boss", sort: "POPULAR" });
  });

  it("son açılan liste gönderi detayındaki geri bağlantısı için hatırlanır", () => {
    rememberLastList({ kind: "forum", forumId: "f" });
    expect(lastVisitedList()).toEqual({ kind: "forum", forumId: "f" });
    rememberLastList({ kind: "feed", query: { scope: "following" } });
    expect(lastVisitedList()).toEqual({ kind: "feed", query: { scope: "following" } });
  });
});

describe("API sorguları", () => {
  it("takip akışı scope=FOLLOWING gönderir; Tümü kapsamı parametre yazmaz", () => {
    expect(buildPostQuery(emptyFilters, { scope: "FOLLOWING" })).toContain("scope=FOLLOWING");
    expect(buildPostQuery(emptyFilters, { scope: "ALL" })).not.toContain("scope");
    expect(buildPostQuery(emptyFilters)).not.toContain("scope");
  });

  it("çoklu sıralama API'ye öncelik sırasıyla tekrarlı sort parametresi olarak gider", () => {
    const query = new URLSearchParams(buildPostQuery({ ...emptyFilters, sort: "MOST_REPOSTED", thenBy: ["MOST_LIKED", "OLDEST"] }));
    expect(query.getAll("sort")).toEqual(["MOST_REPOSTED", "MOST_LIKED", "OLDEST"]);
    expect(new URLSearchParams(buildPostQuery(emptyFilters)).getAll("sort")).toEqual(["NEWEST"]);
  });

  it("forum listesi: arama, tekrarsız en çok 20 oyun kimliği ve takip süzgeci", () => {
    const ids = Array.from({ length: 25 }, (_, index) => `g${index}`);
    const query = new URLSearchParams(forumListQuery({ q: "  hades ", gameIds: [...ids, "g0"], followed: false, cursor: "c", limit: 8 }));
    expect(query.get("q")).toBe("hades");
    expect(query.getAll("gameIds")).toEqual(ids.slice(0, 20));
    expect(query.get("followed")).toBe("false");
    expect(query.get("cursor")).toBe("c");
    expect(query.get("limit")).toBe("8");
    expect(new URLSearchParams(forumListQuery()).has("followed")).toBe(false);
    expect(new URLSearchParams(forumListQuery({ q: "   " })).has("q")).toBe(false);
  });
});
