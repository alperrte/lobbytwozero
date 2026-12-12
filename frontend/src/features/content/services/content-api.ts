import { apiRequest, apiUrl } from "@/shared/lib/api/client";
import { contentGet, contentSend, contentUpload, type ContentPath } from "./content-http";
import {
  CONTENT_LOCALES,
  CONTENT_TYPES,
  DELETED_ACCOUNT_ID,
  type AuthorCard,
  type Campaign,
  type Category,
  type ContentCard,
  type ContentDetail,
  type ContentImage,
  type ContentLocale,
  type ContentSource,
  type ContentStatus,
  type ContentType,
  type EventSummary,
  type GameCard,
  type LocaleText,
  type ManagedCard,
  type ModerationAction,
  type Page
} from "../types/content.types";

/* ------------------------------ Güvenli ayrıştırma ------------------------------ */

type Raw = Record<string, unknown>;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: unknown): value is string {
  return typeof value === "string" && UUID.test(value);
}

const record = (value: unknown): Raw => (typeof value === "object" && value !== null ? (value as Raw) : {});
const text = (value: unknown): string | null => (typeof value === "string" ? value : null);
const uuidOrNull = (value: unknown): string | null => (isUuid(value) ? value : null);
const list = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const strings = (value: unknown): string[] => list(value).filter((item): item is string => typeof item === "string");
const oneOf = <T extends string>(value: unknown, allowed: readonly T[]): T | null =>
  typeof value === "string" && (allowed as readonly string[]).includes(value) ? (value as T) : null;

const STATUSES: readonly ContentStatus[] = ["DRAFT", "PUBLISHED", "REMOVED", "ARCHIVED"];
const IMAGE_PATH = /^\/api\/v1\/content\/contents\/[0-9a-f-]{36}\/images\/[0-9a-f-]{36}$/i;

/** Görsel adresi yalnız content-service'in kendi görsel yolu olabilir; başka adres yok sayılır. */
export function imageSrc(path: unknown): string | null {
  return typeof path === "string" && IMAGE_PATH.test(path) ? apiUrl(path as `/${string}`) : null;
}

function toCampaign(value: unknown): Campaign | null {
  const raw = record(value);
  const endsAt = text(raw.endsAt);
  const status = oneOf(raw.status, ["UPCOMING", "ACTIVE", "EXPIRED"] as const);
  return endsAt && status ? { startsAt: text(raw.startsAt), endsAt, status } : null;
}

function toImage(value: unknown): ContentImage[] {
  const raw = record(value);
  const src = imageSrc(raw.contentUrl);
  if (!isUuid(raw.id) || !isUuid(raw.contentId) || !src) return [];
  return [
    {
      id: raw.id,
      contentId: raw.contentId,
      width: typeof raw.width === "number" ? raw.width : 0,
      height: typeof raw.height === "number" ? raw.height : 0,
      sortOrder: typeof raw.sortOrder === "number" ? raw.sortOrder : 0,
      src,
      altTr: text(raw.altTr),
      altEn: text(raw.altEn)
    }
  ];
}

function toSource(value: unknown): ContentSource[] {
  const raw = record(value);
  const title = text(raw.title);
  const url = text(raw.url);
  // Sunucu yalnız https kabul eder; yine de gösterirken yeniden denetlenir (javascript: vb. asla bağlantı olmaz).
  if (!title || !url || !url.startsWith("https://")) return [];
  return [{ title, url, date: text(raw.date) }];
}

function toCard(value: unknown): ContentCard | null {
  const raw = record(value);
  const type = oneOf(raw.type, CONTENT_TYPES);
  const title = text(raw.title);
  if (!isUuid(raw.id) || !type || title === null) return null;
  return {
    id: raw.id,
    authorId: uuidOrNull(raw.authorId) ?? DELETED_ACCOUNT_ID,
    type,
    locale: oneOf(raw.locale, CONTENT_LOCALES) ?? "tr",
    title,
    summary: text(raw.summary),
    gameId: uuidOrNull(raw.gameId),
    categories: strings(raw.categories),
    coverSrc: imageSrc(raw.coverImageUrl),
    coverAlt: text(raw.coverImageAlt),
    featured: raw.featured === true,
    publishedAt: text(raw.publishedAt),
    eventId: uuidOrNull(raw.eventId),
    campaign: toCampaign(raw.campaign)
  };
}

function toManaged(value: unknown): ManagedCard | null {
  const card = toCard(value);
  const raw = record(value);
  const status = oneOf(raw.status, STATUSES);
  if (!card || !status) return null;
  return {
    ...card,
    status,
    createdAt: text(raw.createdAt) ?? "",
    updatedAt: text(raw.updatedAt) ?? "",
    removedAt: text(raw.removedAt),
    removalReason: text(raw.removalReason)
  };
}

export function toDetail(value: unknown): ContentDetail {
  const raw = record(value);
  const card = toCard(value);
  const status = oneOf(raw.status, STATUSES);
  if (!card || !status) throw new Error("CONTENT_RESPONSE_INVALID");
  const locales = strings(raw.availableLocales).filter((locale): locale is ContentLocale =>
    (CONTENT_LOCALES as readonly string[]).includes(locale)
  );
  return {
    id: card.id,
    authorId: card.authorId,
    type: card.type,
    status,
    locale: card.locale,
    title: card.title,
    summary: card.summary,
    body: text(raw.body),
    images: list(raw.images).flatMap(toImage).sort((left, right) => left.sortOrder - right.sortOrder),
    createdAt: text(raw.createdAt) ?? "",
    updatedAt: text(raw.updatedAt) ?? "",
    gameId: card.gameId,
    categories: card.categories,
    sources: list(raw.sources).flatMap(toSource),
    featured: card.featured,
    publishedAt: card.publishedAt,
    availableLocales: locales.length > 0 ? locales : [card.locale],
    removedAt: text(raw.removedAt),
    removalReason: text(raw.removalReason),
    eventId: card.eventId,
    campaign: card.campaign
  };
}

function toPage<T>(value: unknown, map: (item: unknown) => T | null): Page<T> {
  const raw = record(value);
  return {
    items: list(raw.items).flatMap((item) => {
      const mapped = map(item);
      return mapped === null ? [] : [mapped];
    }),
    nextCursor: text(raw.nextCursor)
  };
}

/* ---------------------------------- Okuma ---------------------------------- */

const base = "/api/v1/content";

export async function fetchCategories(signal?: AbortSignal): Promise<Category[]> {
  const response = await contentGet<unknown>(`${base}/categories`, signal);
  return list(response).flatMap((item) => {
    const raw = record(item);
    const code = text(raw.code);
    const kind = oneOf(raw.kind, ["PLATFORM", "TOPIC"] as const);
    const nameTr = text(raw.nameTr);
    const nameEn = text(raw.nameEn);
    return code && kind && nameTr && nameEn ? [{ code, kind, nameTr, nameEn }] : [];
  });
}

/** Herkese açık akış sorgusu; parametreler `content-query.ts` içinde doğrulanmış olarak üretilir. */
export async function fetchFeed(query: URLSearchParams, signal?: AbortSignal): Promise<Page<ContentCard>> {
  return toPage(await contentGet<unknown>(`${base}/contents?${query}`, signal), toCard);
}

export async function fetchContent(contentId: string, locale: ContentLocale | null, signal?: AbortSignal): Promise<ContentDetail> {
  const query = locale ? `?locale=${locale}` : "";
  return toDetail(await contentGet<unknown>(`${base}/contents/${contentId}${query}`, signal));
}

export type ManagedQuery = { scope: "OWN" | "OFFICIAL"; status: ContentStatus | ""; type: ContentType | ""; locale: ContentLocale };

export async function fetchManaged(query: ManagedQuery, cursor: string | null, signal?: AbortSignal): Promise<Page<ManagedCard>> {
  const params = new URLSearchParams({ scope: query.scope, locale: query.locale, limit: "20" });
  if (query.status) params.set("status", query.status);
  if (query.type) params.set("type", query.type);
  if (cursor) params.set("cursor", cursor);
  return toPage(await contentGet<unknown>(`${base}/me/contents?${params}`, signal), toManaged);
}

export async function fetchModerationHistory(contentId: string, signal?: AbortSignal): Promise<ModerationAction[]> {
  const response = await contentGet<unknown>(`${base}/moderation/contents/${contentId}/actions`, signal);
  return list(response).flatMap((item) => {
    const raw = record(item);
    const action = oneOf(raw.action, ["REMOVE", "RESTORE"] as const);
    const resultingStatus = oneOf(raw.resultingStatus, STATUSES);
    const createdAt = text(raw.createdAt);
    if (!isUuid(raw.id) || !action || !resultingStatus || !createdAt) return [];
    return [
      {
        id: raw.id,
        action,
        resultingStatus,
        actorId: uuidOrNull(raw.actorId),
        actorRole: oneOf(raw.actorRole, ["MODERATOR", "ADMIN"] as const),
        reason: text(raw.reason),
        createdAt
      }
    ];
  });
}

/* ---------------------------------- Yazma ---------------------------------- */

const contentPath = (contentId: string): ContentPath => `${base}/contents/${contentId}`;
const send = async (path: ContentPath, method: "POST" | "PUT" | "PATCH" | "DELETE", payload?: unknown) =>
  toDetail(await contentSend<unknown>(path, method, payload));

/** Yeni taslak: yazar ve durum sunucuda belirlenir; boş özet/gövde gönderilmez. */
export function createDraft(input: { type: ContentType; locale: ContentLocale; text: LocaleText }) {
  const payload: Record<string, string> = { type: input.type, locale: input.locale, title: input.text.title.trim() };
  if (input.text.summary.trim()) payload.summary = input.text.summary;
  if (input.text.body.trim()) payload.body = input.text.body;
  return send(`${base}/contents`, "POST", payload);
}

/** Ana dildeki metnin kısmi güncellemesi: yalnız değişen alanlar gönderilir; boş özet/gövde alanı temizler. */
export function updateText(contentId: string, change: Partial<LocaleText>) {
  return send(contentPath(contentId), "PATCH", change);
}

export const deleteContent = (contentId: string) => contentSend<void>(contentPath(contentId), "DELETE");
export const publishContent = (contentId: string) => send(`${contentPath(contentId)}/publish`, "POST");
export const featureContent = (contentId: string) => send(`${contentPath(contentId)}/featured`, "PUT");
export const unfeatureContent = (contentId: string) => send(`${contentPath(contentId)}/featured`, "DELETE");

export const putTranslation = (contentId: string, locale: ContentLocale, value: LocaleText) =>
  send(`${contentPath(contentId)}/translations/${locale}`, "PUT", { title: value.title.trim(), summary: value.summary, body: value.body });
export const deleteTranslation = (contentId: string, locale: ContentLocale) =>
  send(`${contentPath(contentId)}/translations/${locale}`, "DELETE");

export const replaceCategories = (contentId: string, categories: readonly string[]) =>
  send(`${contentPath(contentId)}/categories`, "PUT", { categories });
export const replaceSources = (contentId: string, sources: readonly ContentSource[]) =>
  send(`${contentPath(contentId)}/sources`, "PUT", {
    sources: sources.map((source) => ({ title: source.title.trim(), url: source.url.trim(), ...(source.date ? { date: source.date } : {}) }))
  });

export const linkGame = (contentId: string, gameId: string) => send(`${contentPath(contentId)}/game`, "PUT", { gameId });
export const unlinkGame = (contentId: string) => send(`${contentPath(contentId)}/game`, "DELETE");
export const linkEvent = (contentId: string, eventId: string) => send(`${contentPath(contentId)}/event`, "PUT", { eventId });
export const unlinkEvent = (contentId: string) => send(`${contentPath(contentId)}/event`, "DELETE");

/** Kampanya: tarihler ISO-8601 anı (UTC) olarak gönderilir; başlangıç isteğe bağlıdır. */
export const scheduleCampaign = (contentId: string, startsAt: string | null, endsAt: string) =>
  send(`${contentPath(contentId)}/campaign`, "PUT", startsAt ? { startsAt, endsAt } : { endsAt });
export const removeCampaign = (contentId: string) => send(`${contentPath(contentId)}/campaign`, "DELETE");

export async function uploadImage(contentId: string, file: File, alt: { altTr?: string; altEn?: string }): Promise<ContentImage> {
  const [image] = toImage(await contentUpload<unknown>(`${contentPath(contentId)}/images`, file, alt));
  if (!image) throw new Error("CONTENT_RESPONSE_INVALID");
  return image;
}

export const deleteImage = (contentId: string, imageId: string) =>
  contentSend<void>(`${contentPath(contentId)}/images/${imageId}`, "DELETE");

/* ----------------------- Diğer servisler (yalnız okuma) ----------------------- */

const MEDIA_PATH = /^\/api\/v1\/user\/media\/[0-9a-f]{32}(-s)?\.(jpg|png|gif)$/;

/** Avatar yalnız Gateway'in kullanıcı medya yolu ya da https olabilir; başka biçim gösterilmez. */
export function safeAvatarUrl(value: unknown): string | null {
  if (typeof value !== "string" || value === "") return null;
  if (MEDIA_PATH.test(value)) return apiUrl(value as `/${string}`);
  try {
    return new URL(value).protocol === "https:" ? value : null;
  } catch {
    return null;
  }
}

/**
 * Yazar kartları: User Service toplu ucu (`POST /api/v1/user/profiles/batch`, misafire açık; çerez varsa CSRF ister).
 * Benzersiz kimlikler tek istekte gider (en çok 50); silinmiş hesap kimliği gönderilmez. Yanıtta olmayan yazar anonimdir.
 */
export async function fetchAuthorCards(userIds: readonly string[], signal?: AbortSignal): Promise<AuthorCard[]> {
  const ids = [...new Set(userIds)].filter((id) => isUuid(id) && id !== DELETED_ACCOUNT_ID).slice(0, 50);
  if (ids.length === 0) return [];
  const response = record(await contentSend<unknown>("/api/v1/user/profiles/batch", "POST", { userIds: ids }, signal));
  return list(response.items).flatMap((item) => {
    const raw = record(item);
    if (!isUuid(raw.userId)) return [];
    return [
      {
        userId: raw.userId,
        username: text(raw.username),
        displayName: text(raw.displayName),
        avatarUrl: safeAvatarUrl(record(raw.avatar).small ?? record(raw.avatar).large)
      }
    ];
  });
}

function toGameCard(value: unknown): GameCard[] {
  const raw = record(value);
  const title = text(raw.title);
  if (!isUuid(raw.gameId) || !title) return [];
  const cover = text(raw.coverUrl);
  let coverUrl: string | null = null;
  try {
    coverUrl = cover && new URL(cover).protocol === "https:" ? cover : null;
  } catch {
    coverUrl = null;
  }
  return [{ gameId: raw.gameId, title, coverUrl }];
}

/** Oyun kartları: Game Service toplu ucu (anonim, CSRF muaf). `unavailable` oyunlar listeden düşer. */
export async function fetchGameCards(gameIds: readonly string[], signal?: AbortSignal): Promise<GameCard[]> {
  const ids = [...new Set(gameIds)].filter(isUuid).slice(0, 50);
  if (ids.length === 0) return [];
  const response = record(
    await apiRequest<unknown>("/api/v1/game/games/batch", {
      method: "POST",
      signal,
      cache: "no-store",
      // Anonim uç: çerez gönderilirse Gateway CSRF ister (403 CSRF_TOKEN_INVALID). Review tüketici sözleşmesiyle aynı.
      credentials: "omit",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ gameIds: ids })
    })
  );
  return list(response.items).flatMap(toGameCard);
}

/** Oyun seçici araması (Game yerel katalog, anonim). */
export async function searchGames(q: string, signal?: AbortSignal): Promise<GameCard[]> {
  const query = new URLSearchParams({ q: q.trim(), size: "8" });
  const response = record(
    await apiRequest<unknown>(`/api/v1/game/games/search?${query}`, { signal, cache: "no-store", headers: { Accept: "application/json" } })
  );
  return list(response.items).flatMap((item) => toGameCard(record(item).game));
}

function toEvent(value: unknown): EventSummary | null {
  const raw = record(value);
  const title = text(raw.title);
  const startsAt = text(raw.startsAt);
  const endsAt = text(raw.endsAt);
  const status = oneOf(raw.status, ["PLANNED", "ACTIVE", "COMPLETED", "CANCELLED"] as const);
  return isUuid(raw.id) && title && startsAt && endsAt && status ? { id: raw.id, title, startsAt, endsAt, status } : null;
}

/** Etkinlik arama (Event, oturum ister): yalnız açık (bitmemiş, iptal edilmemiş) etkinlikler döner. */
export async function searchEvents(q: string, signal?: AbortSignal): Promise<EventSummary[]> {
  const query = new URLSearchParams({ size: "10" });
  if (q.trim()) query.set("q", q.trim());
  const response = record(
    await apiRequest<unknown>(`/api/v1/event/events?${query}`, { signal, cache: "no-store", headers: { Accept: "application/json" } })
  );
  return list(response.items).flatMap((item) => {
    const event = toEvent(item);
    return event ? [event] : [];
  });
}

/** Etkinlik detayı (Event, oturum ister): duyurudaki güncel durum bandı için. */
export async function fetchEvent(eventId: string, signal?: AbortSignal): Promise<EventSummary | null> {
  return toEvent(await apiRequest<unknown>(`/api/v1/event/events/${eventId}`, { signal, cache: "no-store", headers: { Accept: "application/json" } }));
}
