import { fetchFeed } from "@/features/content/services/content-api";
import { EMPTY_FILTERS, feedQuery } from "@/features/content/services/content-query";
import type { ContentLocale } from "@/features/content/types/content.types";
import { apiRequest } from "@/shared/lib/api/client";

/** Akıştaki satır türü. Yeni bir kaynak eklemek için buraya tür, `feedSources` listesine de bir kayıt eklenir. */
export type FeedKind = "post" | "news" | "event" | "listing" | "deal";

export type FeedItem = {
  /** Tür içinde benzersiz kimlik (yönlendirme ve anahtar için). */
  id: string;
  kind: FeedKind;
  title: string;
  /** Sıralama ve "x dk önce" gösterimi için ISO-8601 an. Etkinlikte başlangıç zamanıdır. */
  at: string;
  /** Satırın ikinci satırı için ham alanlar; metin bileşende çevrilir. */
  game?: string;
  players?: number;
  price?: string;
};

type Context = { locale: ContentLocale; signal: AbortSignal };

export type FeedSource = {
  kind: FeedKind;
  /** `true` ise yalnız oturum açmış kullanıcıda çağrılır (misafire bu uç 401 döner). */
  member: boolean;
  load: (context: Context) => Promise<FeedItem[]>;
};

const MAX_TITLE = 110;

function rec(value: unknown): Record<string, unknown> {
  return typeof value === "object" && value !== null ? (value as Record<string, unknown>) : {};
}

function rows(value: unknown): Record<string, unknown>[] {
  const items = rec(value).items;
  return Array.isArray(items) ? items.map(rec) : [];
}

function str(value: unknown): string | null {
  return typeof value === "string" && value.trim() ? value.trim() : null;
}

function validAt(value: unknown): string | null {
  const text = str(value);
  return text !== null && !Number.isNaN(Date.parse(text)) ? text : null;
}

function clip(text: string): string {
  const single = text.replace(/\s+/g, " ");
  return single.length > MAX_TITLE ? `${single.slice(0, MAX_TITLE - 1)}…` : single;
}

function read(path: `/${string}`, signal: AbortSignal): Promise<unknown> {
  return apiRequest<unknown>(path, { signal, cache: "no-store", headers: { Accept: "application/json" } });
}

export function toPostItems(value: unknown): FeedItem[] {
  return rows(value).flatMap((raw) => {
    const id = str(raw.id);
    const at = validAt(raw.createdAt);
    const title = str(raw.title) ?? str(raw.body);
    return id && at && title ? [{ id, kind: "post" as const, title: clip(title), at }] : [];
  });
}

export function toEventItems(value: unknown): FeedItem[] {
  return rows(value).flatMap((raw) => {
    const id = str(raw.id);
    const at = validAt(raw.startsAt);
    const title = str(raw.title);
    return id && at && title ? [{ id, kind: "event" as const, title: clip(title), at }] : [];
  });
}

export function toListingItems(value: unknown): FeedItem[] {
  return rows(value).flatMap((raw) => {
    const id = str(raw.id);
    const at = validAt(raw.createdAt);
    const game = str(raw.gameTitle);
    const players = typeof raw.playersNeeded === "number" ? raw.playersNeeded : undefined;
    return id && at && game ? [{ id, kind: "listing" as const, title: clip(game), at, game, players }] : [];
  });
}

export function toDealItems(value: unknown): FeedItem[] {
  return rows(value).flatMap((raw) => {
    const id = str(raw.id);
    const at = validAt(raw.createdAt);
    const title = str(raw.title);
    if (!id || !at || !title || raw.expired === true) return [];
    const price = typeof raw.newPrice === "number" || typeof raw.newPrice === "string" ? `${raw.newPrice} ${str(raw.currency) ?? ""}`.trim() : undefined;
    return [{ id, kind: "deal" as const, title: clip(title), at, price }];
  });
}

/**
 * Akış kaynakları. İnceleme/yorum ve Steam aktif oyuncu satırları ilgili servislerde uç hazır olunca buraya tek kayıtla eklenir
 * (bkz. wt/notlar/anasayfa-faz2-uc-onerileri.md). Var olmayan bir uç için kayıt yazılmaz.
 */
export const feedSources: readonly FeedSource[] = [
  {
    kind: "post",
    member: false,
    load: async ({ signal }) => toPostItems(await read("/api/v1/community/posts?sort=NEWEST&limit=10", signal))
  },
  {
    kind: "news",
    member: false,
    load: async ({ locale, signal }) => {
      const page = await fetchFeed(feedQuery(EMPTY_FILTERS, locale, { limit: 6 }), signal);
      return page.items.flatMap((card) => (card.publishedAt ? [{ id: card.id, kind: "news" as const, title: clip(card.title), at: card.publishedAt }] : []));
    }
  },
  {
    kind: "event",
    member: true,
    load: async ({ signal }) => toEventItems(await read("/api/v1/event/events?page=0&size=6", signal))
  },
  {
    kind: "listing",
    member: true,
    load: async ({ signal }) => toListingItems(await read("/api/v1/lfp/listings?limit=6", signal))
  },
  {
    kind: "deal",
    member: true,
    load: async ({ signal }) => toDealItems(await read("/api/v1/hardware/deal-posts?sort=NEW&size=6", signal))
  }
];

/** Yaklaşan en çok iki etkinlik en üstte (yakından uzağa), kalanı en yeniden eskiye. */
export function arrangeFeed(items: readonly FeedItem[], now: number = Date.now()): FeedItem[] {
  const events = items.filter((item) => item.kind === "event" && Date.parse(item.at) >= now - 3_600_000).sort((a, b) => Date.parse(a.at) - Date.parse(b.at)).slice(0, 2);
  const pinned = new Set(events);
  const rest = items.filter((item) => !pinned.has(item) && item.kind !== "event").sort((a, b) => Date.parse(b.at) - Date.parse(a.at));
  return [...events, ...rest];
}

/** Her kaynağı bağımsız çalıştırır; hata veren ya da boş kaynak sessizce düşer, diğerleri etkilenmez. */
export async function loadHomeFeed(member: boolean, context: Context, sources: readonly FeedSource[] = feedSources): Promise<FeedItem[]> {
  const settled = await Promise.allSettled(sources.filter((source) => member || !source.member).map((source) => source.load(context)));
  return arrangeFeed(settled.flatMap((result) => (result.status === "fulfilled" ? result.value : [])));
}
