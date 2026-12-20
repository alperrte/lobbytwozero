import { emptyFilters, postCategories, type PostCategory, type PostFilters, type PostView } from "../types/community.types";
import { DATE_PATTERN, isUuid, MAX_QUERY } from "./post-query";

/**
 * "Gönderilerim" iki görünümdür; ikisi de aynı karma kayıt listesinden (`GET /users/{id}/posts`) türetilir:
 * `posts` = kendi oluşturduğum tüm özgün gönderiler (metin ve görselli), `reposts` = yeniden paylaşımlarım.
 */
export type MyPostsView = "posts" | "reposts";

/** Bu görünümde API'nin gerçekten desteklediği süzgeçler: yalnız Gönderilerim'de arama/oyun/kategori/tarih vardır. */
export function supportsFilters(view: MyPostsView): boolean {
  return view === "posts";
}

/** Yalnız yeni/eski sıralaması sunulur (Popüler bu sayfada yoktur). */
export function normalizeSort(value: string | null | undefined): PostFilters["sort"] {
  return value === "OLDEST" || value === "oldest" ? "OLDEST" : "NEWEST";
}

/**
 * URL sorgusundan süzgeçler; geçersiz değerler sessizce varsayılana düşer (URL'ye güvenilmez): oyun kimliği UUID,
 * kategori bilinen değerlerden biri, tarihler `YYYY-MM-DD` olmalı, arama metni en çok `MAX_QUERY` karakter alınır.
 * Yeniden paylaşımlar görünümünde yalnız sıralama okunur. `get` genellikle `searchParams.get`'tir.
 */
export function filtersFromParams(get: (key: string) => string | null, view: MyPostsView): PostFilters {
  const sort = normalizeSort(get("sort"));
  if (!supportsFilters(view)) return { ...emptyFilters, sort };
  const category = get("category") as PostCategory | null;
  const game = get("game");
  const from = get("from");
  const to = get("to");
  return {
    q: (get("q") ?? "").slice(0, MAX_QUERY),
    gameId: game && isUuid(game) ? game : "",
    category: category && (postCategories as readonly string[]).includes(category) ? category : "",
    fromDate: from && DATE_PATTERN.test(from) ? from : "",
    toDate: to && DATE_PATTERN.test(to) ? to : "",
    sort
  };
}

/** Süzgeçleri URL sorgusuna çevirir; varsayılan değerler yazılmaz. */
export function paramsFromFilters(filters: PostFilters): Record<string, string> {
  const params: Record<string, string> = {};
  if (filters.q.trim()) params.q = filters.q.trim();
  if (filters.gameId) params.game = filters.gameId;
  if (filters.category) params.category = filters.category;
  if (filters.fromDate) params.from = filters.fromDate;
  if (filters.toDate) params.to = filters.toDate;
  if (filters.sort === "OLDEST") params.sort = "oldest";
  return params;
}

/**
 * "Gönderilerim" profil sekmesidir (Profil → Gönderilerim). Sekme ve görünüm adreste tutulur ki detaydan/düzenlemeden
 * geri dönünce ya da sayfa yenilenince aynı sekme ve süzgeçler açılsın. Eski `/community/mine` adresleri buraya yönlenir.
 */
const MY_POSTS_TAB = "posts";
/** "Gönderilerim" sekmesinin profil adresi (özgün gönderiler görünümü). */
export const MY_POSTS_HREF = { pathname: "/profile", query: { tab: MY_POSTS_TAB } } as const;
/** "Gönderilerim" sekmesinin yeniden paylaşımlar görünümünün profil adresi. */
export const MY_REPOSTS_HREF = { pathname: "/profile", query: { tab: MY_POSTS_TAB, view: "reposts" } } as const;

/** Adresteki `view` parametresinden görünümü okur; bilinmeyen değer `posts` sayılır. */
export function viewFromParams(get: (key: string) => string | null): MyPostsView {
  return get("view") === "reposts" ? "reposts" : "posts";
}

/** Profil adresinin sorgusu: sekme + görünüm + süzgeçler (varsayılanlar yazılmaz). */
export function myPostsQuery(view: MyPostsView, filters: PostFilters): Record<string, string> {
  return { tab: MY_POSTS_TAB, ...(view === "reposts" ? { view: "reposts" } : {}), ...paramsFromFilters(filters) };
}

/** Etkin süzgeç sayısı ("Filtrele (2)"); sıralama süzgeç sayılmaz. */
export function activeFilterCount(filters: PostFilters): number {
  return [filters.q.trim(), filters.gameId, filters.category, filters.fromDate, filters.toDate].filter(Boolean).length;
}

/** Görünüme ait gönderi mi? Gönderilerim yalnız özgün gönderileri (metin ve görselli), diğeri yalnız yeniden paylaşımları içerir. */
export function belongsToView(post: PostView, view: MyPostsView): boolean {
  return view === "reposts" ? post.repostOf !== null : post.repostOf === null;
}
