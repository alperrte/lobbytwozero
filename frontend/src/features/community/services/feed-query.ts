import { sortKeys, withSortKeys, type FeedScope, type PostFilters, type PostSort } from "../types/community.types";
import { filtersFromParams, paramsFromFilters } from "./my-posts-query";

/**
 * Akışın adresteki durumu: kapsam (Tümü / Takip ettiklerim) ve süzgeçler. Adreste tutulur ki gönderi detayından geri
 * dönünce, sayfa yenilenince ya da bağlantı paylaşılınca aynı görünüm açılsın. Geçersiz değerler varsayılana düşer.
 * Bu işlev `?scope=following` parametresini kapsama çevirir; başka her değer `ALL` (Tümü) olur.
 */
export function feedScopeFromParams(get: (key: string) => string | null): FeedScope {
  return get("scope") === "following" ? "FOLLOWING" : "ALL";
}

/** Adresteki sıralama adları (öncelik sırasıyla, virgülle): `?sort=liked,reposted,oldest`. */
const SORT_SLUGS: Record<PostSort, string> = {
  NEWEST: "newest",
  OLDEST: "oldest",
  POPULAR: "popular",
  MOST_LIKED: "liked",
  MOST_REPOSTED: "reposted"
};
/** Aynı anda birleştirilebilecek en çok sıralama ölçütü sayısı. */
const MAX_SORTS = 4;

/**
 * Adresten sıralama ölçütleri: bilinmeyen ve tekrarlanan adlar atlanır; En yeni ile En eski birlikte gelirse önce yazılan
 * kalır (sunucu ikisini birlikte reddeder). Hiçbiri yoksa En yeni.
 */
function sortKeysFromParam(value: string | null): PostSort[] {
  const keys: PostSort[] = [];
  for (const slug of (value ?? "").split(",")) {
    const key = (Object.keys(SORT_SLUGS) as PostSort[]).find((candidate) => SORT_SLUGS[candidate] === slug.trim());
    if (!key || keys.includes(key) || keys.length === MAX_SORTS) continue;
    if ((key === "NEWEST" && keys.includes("OLDEST")) || (key === "OLDEST" && keys.includes("NEWEST"))) continue;
    keys.push(key);
  }
  return keys.length > 0 ? keys : ["NEWEST"];
}

/** Akış adresinden süzgeçleri (arama, oyun, kategori, tarih) ve çoklu sıralamayı okur; geçersiz değerler varsayılana düşer. */
export function feedFiltersFromParams(get: (key: string) => string | null): PostFilters {
  return withSortKeys(filtersFromParams(get, "posts"), sortKeysFromParam(get("sort")));
}

/**
 * Akış adresinin sorgusu; varsayılan değerler (Tümü, yalnız En yeni) yazılmaz. Sıralama ölçütleri öncelik sırasıyla
 * virgülle birleştirilir (`?sort=liked,reposted`).
 */
export function feedQuery(scope: FeedScope, filters: PostFilters): Record<string, string> {
  const params = paramsFromFilters(filters);
  delete params.sort;
  const keys = sortKeys(filters);
  const isDefault = keys.length === 1 && keys[0] === "NEWEST";
  return {
    ...(scope === "FOLLOWING" ? { scope: "following" } : {}),
    ...params,
    ...(isDefault ? {} : { sort: keys.map((key) => SORT_SLUGS[key]).join(",") })
  };
}

/** Gönderi detayındaki "geri" bağlantısı için son açılan liste: akış (kapsam ve süzgeçleriyle) ya da bir forum sayfası. */
export type LastList = { kind: "feed"; query: Record<string, string> } | { kind: "forum"; forumId: string };

/** Son açılan liste yalnız bellekte tutulur (sayfa yenilenince kaybolur; o zaman gönderi detayındaki "geri" bağlantısı gönderinin forumuna, forumu yoksa akışa gider). */
let lastList: LastList | null = null;

/** Kullanıcı bir listeden gönderi detayına geçerken o listeyi kaydeder. */
export function rememberLastList(list: LastList): void {
  lastList = list;
}

/** Son kaydedilen listeyi döndürür; yoksa `null`. */
export function lastVisitedList(): LastList | null {
  return lastList;
}
