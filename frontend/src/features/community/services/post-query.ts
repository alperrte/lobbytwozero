import { sortKeys, type FeedScope, type PostFilters } from "../types/community.types";

/** Cursor tabanlı sayfalamada bir istekte istenen kayıt sayısı (akış, yorum ve forum listeleri ortak kullanır). */
export const PAGE_SIZE = 20;
/** Sunucuya gönderilen arama metninin en kısa uzunluğu; daha kısa metin arama sayılmaz. */
export const MIN_QUERY = 2;
/** Arama metninin en uzun uzunluğu (sunucu sınırıyla aynı); arama alanları `maxLength` olarak da bunu kullanır. */
export const MAX_QUERY = 100;

/** Arama alanlarında yazmayı bıraktıktan sonra isteğin atılmasına kadar beklenen süre (ms). */
export const SEARCH_DEBOUNCE_MS = 300;

/** `YYYY-MM-DD` biçimindeki tarih (tarih seçicinin ve adres sorgusunun biçimi). */
export const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Değerin UUID biçiminde olup olmadığını söyler; adresten gelen kimlikler sunucuya gitmeden bununla süzülür. */
export const isUuid = (value: string): boolean => UUID.test(value);

/** `YYYY-MM-DD` metnini yerel gün başı olarak ayrıştırır; biçim ya da tarih geçersizse `undefined` döner. */
function parseLocalDay(date: string): Date | undefined {
  if (!DATE_PATTERN.test(date)) return undefined;
  const value = new Date(`${date}T00:00:00`);
  return Number.isNaN(value.getTime()) ? undefined : value;
}

/** Yerel gün başı → UTC anı (`from` dahil). Geçersiz tarih `undefined`. */
export function startOfLocalDay(date: string): string | undefined {
  return parseLocalDay(date)?.toISOString();
}

/** Seçilen son günü dahil saymak için ertesi yerel gün başı (`to` hariç). */
export function endOfLocalDayExclusive(date: string): string | undefined {
  const value = parseLocalDay(date);
  if (!value) return undefined;
  value.setDate(value.getDate() + 1);
  return value.toISOString();
}

/** `q` 2-100 karakter olmalıdır; kısa metin sunucuya gönderilmez (400 yerine arama yok sayılır). */
export function normalizedSearch(q: string): string | undefined {
  const value = q.trim();
  return value.length >= MIN_QUERY ? value.slice(0, MAX_QUERY) : undefined;
}

/** `from` ≥ `to` ise sunucu 400 verir; arayüz bunu form hatası olarak gösterir. */
export function isInvalidRange(filters: Pick<PostFilters, "fromDate" | "toDate">): boolean {
  const from = startOfLocalDay(filters.fromDate);
  const to = endOfLocalDayExclusive(filters.toDate);
  return from !== undefined && to !== undefined && from >= to;
}

/**
 * Akış sorgusu: yalnız API'nin desteklediği parametreler. İmleç, aynı filtre ve `sort` ile istenmelidir.
 * Tarih aralığı çelişkiliyse (`from` ≥ `to`) tarih parametreleri hiç eklenmez; ölçütler öncelik sırasıyla tekrarlanan
 * `sort` parametresi olarak gider. `scope: "FOLLOWING"` yalnız takip edilen forumların gönderilerini ister.
 */
export function buildPostQuery(
  filters: PostFilters,
  options: { forumId?: string; cursor?: string | null; limit?: number; scope?: FeedScope } = {}
): string {
  const query = new URLSearchParams();
  const q = normalizedSearch(filters.q);
  if (q) query.set("q", q);
  if (filters.gameId && isUuid(filters.gameId)) query.set("gameId", filters.gameId);
  if (options.forumId && isUuid(options.forumId)) query.set("forumId", options.forumId);
  if (filters.category) query.set("category", filters.category);
  if (!isInvalidRange(filters)) {
    const from = startOfLocalDay(filters.fromDate);
    const to = endOfLocalDayExclusive(filters.toDate);
    if (from) query.set("from", from);
    if (to) query.set("to", to);
  }
  // Ölçütler öncelik sırasıyla tekrarlanan "sort" parametresiyle gider (sunucu sırayı korur).
  for (const key of sortKeys(filters)) query.append("sort", key);
  if (options.scope === "FOLLOWING") query.set("scope", "FOLLOWING");
  query.set("limit", String(options.limit ?? PAGE_SIZE));
  if (options.cursor) query.set("cursor", options.cursor);
  return query.toString();
}
