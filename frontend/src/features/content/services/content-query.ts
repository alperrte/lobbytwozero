import { LIMITS, searchIssue } from "../schemas/content.schema";
import { isUuid } from "./content-api";
import type { ContentLocale, DatePeriod, FeedFilters } from "../types/content.types";

/**
 * Topluluk → Haberler akış filtreleri URL query'sinde taşınır (paylaşılabilir, geri/ileri çalışır). Geçersiz değer sessizce
 * yok sayılır; API'ye yalnız sözleşmeye uyan parametre gider (`ContentFeedRequest`: `q`, `categories` ≤ 10, `matchGameIds`
 * ≤ 10, `from`, `gameId`, `eventId`). Akış her zaman yayın tarihine göre en yeniden eskiye sıralanır (sunucu sırası).
 */
export const EMPTY_FILTERS: FeedFilters = { q: "", categories: [], gameId: "", period: "", eventId: "" };

const PERIODS: readonly DatePeriod[] = ["day", "week", "month", "year"];
const CATEGORY_CODE = /^[A-Z][A-Z0-9_]{0,31}$/;
/** Dönem süzgeci geriye kaç saat bakar (ay 30, yıl 365 gün sayılır). */
const HOURS: Record<Exclude<DatePeriod, "">, number> = { day: 24, week: 24 * 7, month: 24 * 30, year: 24 * 365 };
const MS_PER_HOUR = 3_600_000;
/** Sunucu sınırı (`ContentFeedRequest.categories` ve `matchGameIds` en çok 10). */
export const MAX_FILTER_CATEGORIES = 10;
const MAX_MATCH_GAMES = 10;

type Params = { get(name: string): string | null; getAll?(name: string): string[] };

/** Kategori kodları: `categories=PC&categories=RPG` ya da eski bağlantılardaki tek `category=PC`; tekrarlar ve geçersizler düşer. */
function categoriesOf(params: Params): string[] {
  const many = params.getAll ? params.getAll("categories") : [];
  const single = params.get("category");
  const codes = [...many.flatMap((value) => value.split(",")), ...(single ? [single] : [])].filter((code) => CATEGORY_CODE.test(code));
  return [...new Set(codes)].slice(0, MAX_FILTER_CATEGORIES);
}

/** URL query'sinden süzgeç okur; geçersiz parçalar boşa düşer (sayfa adresi elle bozulsa da akış açılır). */
export function parseFilters(params: Params): FeedFilters {
  const q = (params.get("q") ?? "").slice(0, LIMITS.searchMax);
  const gameId = params.get("game") ?? "";
  const period = params.get("period") ?? "";
  const eventId = params.get("event") ?? "";
  return {
    q: searchIssue(q) ? "" : q,
    categories: categoriesOf(params),
    gameId: isUuid(gameId) ? gameId : "",
    period: (PERIODS as readonly string[]).includes(period) ? (period as DatePeriod) : "",
    eventId: isUuid(eventId) ? eventId : ""
  };
}

/** Sayfa adresi için query (boş filtreler yazılmaz; kategoriler sıralı ve virgülle tek parametrede). */
export function filtersToSearch(filters: FeedFilters): Record<string, string> {
  const entries: Array<[string, string]> = [
    ["q", filters.q.trim()],
    ["categories", [...filters.categories].sort().join(",")],
    ["game", filters.gameId],
    ["period", filters.period],
    ["event", filters.eventId]
  ];
  return Object.fromEntries(entries.filter(([, value]) => value !== ""));
}

/** En az bir süzgeç etkin mi (yalnız boşluktan oluşan arama metni etkin sayılmaz). */
export function hasActiveFilters(filters: FeedFilters): boolean {
  return Object.keys(filtersToSearch(filters)).length > 0;
}

/**
 * Tarih aralığının başlangıcı. Saat başına yuvarlanır: imleçli sayfalama aynı filtreyle istenmelidir ve "son 24 saat"
 * değeri sayfalar arasında kaymamalıdır.
 */
export function periodStart(period: DatePeriod, now: Date = new Date()): string | null {
  if (!period) return null;
  const anchor = new Date(now);
  anchor.setMinutes(0, 0, 0);
  return new Date(anchor.getTime() - HOURS[period] * MS_PER_HOUR).toISOString();
}

/**
 * `GET /contents` sorgusu. `matchGameIds`, aramanın oyun adı eşleşmeleridir: sunucu metin eşleşmesi VEYA bu oyunlara bağlı
 * haberleri döndürür (diğer süzgeçlerle VE). Kimlikler sıralanır ki aynı arama aynı adresi üretsin.
 */
export function feedQuery(
  filters: FeedFilters,
  locale: ContentLocale,
  options: { cursor?: string | null; limit?: number; now?: Date; matchGameIds?: readonly string[] } = {}
): URLSearchParams {
  const query = new URLSearchParams({ locale, limit: String(options.limit ?? LIMITS.pageSize) });
  const q = filters.q.trim();
  if (q) query.set("q", q);
  for (const code of [...filters.categories].sort()) query.append("categories", code);
  if (filters.gameId) query.set("gameId", filters.gameId);
  if (filters.eventId) query.set("eventId", filters.eventId);
  const from = periodStart(filters.period, options.now);
  if (from) query.set("from", from);
  if (q) {
    for (const id of [...new Set(options.matchGameIds ?? [])].filter(isUuid).sort().slice(0, MAX_MATCH_GAMES)) query.append("matchGameIds", id);
  }
  if (options.cursor) query.set("cursor", options.cursor);
  return query;
}
