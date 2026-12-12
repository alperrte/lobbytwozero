import { LIMITS, searchIssue } from "../schemas/content.schema";
import { isUuid } from "./content-api";
import { CONTENT_TYPES, type CampaignStatus, type ContentLocale, type ContentType, type DatePeriod, type FeedFilters } from "../types/content.types";

/**
 * Akış filtreleri URL query'sinde taşınır (paylaşılabilir, geri/ileri çalışır). Geçersiz değer sessizce yok sayılır;
 * API'ye yalnız sözleşmeye uyan parametre gider (`ContentFeedRequest`).
 */
export const EMPTY_FILTERS: FeedFilters = { q: "", type: "", category: "", gameId: "", period: "", eventId: "", campaignStatus: "" };

const PERIODS: readonly DatePeriod[] = ["day", "week", "month", "year"];
const CAMPAIGN_STATUSES: readonly CampaignStatus[] = ["UPCOMING", "ACTIVE", "EXPIRED"];
const CATEGORY_CODE = /^[A-Z][A-Z0-9_]{0,31}$/;
const HOURS: Record<Exclude<DatePeriod, "">, number> = { day: 24, week: 24 * 7, month: 24 * 30, year: 24 * 365 };

type Params = { get(name: string): string | null };

export function parseFilters(params: Params): FeedFilters {
  const q = (params.get("q") ?? "").slice(0, LIMITS.searchMax);
  const type = params.get("type") ?? "";
  const category = params.get("category") ?? "";
  const gameId = params.get("game") ?? "";
  const period = params.get("period") ?? "";
  const eventId = params.get("event") ?? "";
  const campaignStatus = params.get("campaign") ?? "";
  return {
    q: searchIssue(q) ? "" : q,
    type: (CONTENT_TYPES as readonly string[]).includes(type) ? (type as ContentType) : "",
    category: CATEGORY_CODE.test(category) ? category : "",
    gameId: isUuid(gameId) ? gameId : "",
    period: (PERIODS as readonly string[]).includes(period) ? (period as DatePeriod) : "",
    eventId: isUuid(eventId) ? eventId : "",
    campaignStatus: (CAMPAIGN_STATUSES as readonly string[]).includes(campaignStatus) ? (campaignStatus as CampaignStatus) : ""
  };
}

/** Sayfa adresi için query (boş filtreler yazılmaz). */
export function filtersToSearch(filters: FeedFilters): Record<string, string> {
  const entries: Array<[string, string]> = [
    ["q", filters.q.trim()],
    ["type", filters.type],
    ["category", filters.category],
    ["game", filters.gameId],
    ["period", filters.period],
    ["event", filters.eventId],
    ["campaign", filters.category === "CAMPAIGN" ? filters.campaignStatus : ""]
  ];
  return Object.fromEntries(entries.filter(([, value]) => value !== ""));
}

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
  return new Date(anchor.getTime() - HOURS[period] * 3_600_000).toISOString();
}

/** `GET /contents` sorgusu. `extra` öne çıkan/tür gibi sabit bölüm filtreleridir ve kullanıcı filtresini ezer. */
export function feedQuery(
  filters: FeedFilters,
  locale: ContentLocale,
  options: { cursor?: string | null; limit?: number; featured?: boolean; type?: ContentType; now?: Date } = {}
): URLSearchParams {
  const query = new URLSearchParams({ locale, limit: String(options.limit ?? LIMITS.pageSize) });
  const q = filters.q.trim();
  if (q) query.set("q", q);
  const type = options.type ?? filters.type;
  if (type) query.set("type", type);
  if (filters.category) query.set("category", filters.category);
  if (filters.category === "CAMPAIGN" && filters.campaignStatus) query.set("campaignStatus", filters.campaignStatus);
  if (filters.gameId) query.set("gameId", filters.gameId);
  if (filters.eventId) query.set("eventId", filters.eventId);
  const from = periodStart(filters.period, options.now);
  if (from) query.set("from", from);
  if (options.featured) query.set("featured", "true");
  if (options.cursor) query.set("cursor", options.cursor);
  return query;
}
