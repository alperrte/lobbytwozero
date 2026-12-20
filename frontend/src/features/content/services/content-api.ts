import { apiRequest, apiUrl } from "@/shared/lib/api/client";
import { LIMITS } from "../schemas/content.schema";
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
  type CommentPage,
  type EventSummary,
  type GameCard,
  type Interaction,
  type LocaleText,
  type ManagedCard,
  type NewsComment,
  type Page,
  type VoteDirection,
  type VoteState,
  CATEGORY_KINDS,
  NO_INTERACTION
} from "../types/content.types";

/*
 * Content Service ve diğer servislerle bütün istemci iletişimi bu dosyadadır (uç kataloğu: docs/api.md → CONTENT). Sunucu
 * yanıtları `unknown` kabul edilir; her alan burada doğrulanıp türlenir ve beklenmeyen biçim arayüze taşınmaz.
 */

/* ------------------------------ Güvenli ayrıştırma ------------------------------ */

type Raw = Record<string, unknown>;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Değer biçim olarak UUID mi (yol ve sorgu parametresine konmadan önce kimlikleri doğrulamak için). */
export function isUuid(value: unknown): value is string {
  return typeof value === "string" && UUID.test(value);
}

// Ayrıştırma yardımcıları: beklenmeyen tür hata fırlatmaz, güvenli boş değere düşer (kayıt/alan elenir, ekran çökmez).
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

/** Kampanya nesnesi; bitiş ya da durum eksik/geçersizse kampanya yok sayılır. */
function toCampaign(value: unknown): Campaign | null {
  const raw = record(value);
  const endsAt = text(raw.endsAt);
  const status = oneOf(raw.status, ["UPCOMING", "ACTIVE", "EXPIRED"] as const);
  return endsAt && status ? { startsAt: text(raw.startsAt), endsAt, status } : null;
}

/** Görsel kaydı; kimlikler UUID değilse ya da adres content-service görsel yolu değilse kayıt elenir (boş dizi döner). */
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

/** Kaynak kaydı; ad da güvenli bağlantı da yoksa kayıt elenir. `date` eski kayıtların tarih alanıdır, okunabilir kalır. */
function toSource(value: unknown): ContentSource[] {
  const raw = record(value);
  const title = text(raw.title);
  const url = text(raw.url);
  const safeUrl = url && url.startsWith("https://") ? url : null;
  // Bağlantı isteğe bağlıdır. Sunucu yalnız https kabul eder; yine de gösterirken yeniden denetlenir (javascript: vb. asla
  // bağlantı olmaz, kaynak adı bağlantısız gösterilir).
  if (!title && !safeUrl) return [];
  return [{ title, url: safeUrl, date: text(raw.date) }];
}

const count = (value: unknown): number => (typeof value === "number" && Number.isFinite(value) && value >= 0 ? Math.floor(value) : 0);
const VOTES: readonly VoteDirection[] = ["UP", "DOWN"];

/** Oy/yorum sayaçları: eski sunucu yanıtında alan yoksa sıfır (arayüz uydurma sayı göstermez, yalnız 0). */
export function toInteraction(value: unknown): Interaction {
  const raw = record(value);
  if (Object.keys(raw).length === 0) return NO_INTERACTION;
  const upvoteCount = count(raw.upvoteCount);
  const downvoteCount = count(raw.downvoteCount);
  return {
    upvoteCount,
    downvoteCount,
    score: typeof raw.score === "number" && Number.isFinite(raw.score) ? raw.score : upvoteCount - downvoteCount,
    commentCount: count(raw.commentCount),
    myVote: oneOf(raw.myVote, VOTES)
  };
}

/** Akış kartı; kimlik, tür ya da başlık geçersizse kart elenir. Yazarı olmayan kayıt "silinmiş hesap" sayılır. */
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
    campaign: toCampaign(raw.campaign),
    interaction: toInteraction(raw.interaction)
  };
}

/** Yönetim listesi kartı: akış kartına durum ve zaman damgaları eklenir. */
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

/**
 * İçerik detayı. Kimlik, tür, başlık ya da durum geçersizse `CONTENT_RESPONSE_INVALID` fırlatılır (ekran hata durumunu
 * gösterir). `availableLocales` boş gelirse yalnız içeriğin kendi dili sayılır; görseller sıra numarasına göre dizilir.
 */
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
    sourcePublicationDate: text(raw.sourcePublicationDate),
    featured: card.featured,
    publishedAt: card.publishedAt,
    availableLocales: locales.length > 0 ? locales : [card.locale],
    removedAt: text(raw.removedAt),
    removalReason: text(raw.removalReason),
    eventId: card.eventId,
    campaign: card.campaign,
    interaction: card.interaction
  };
}

/** İmleçli liste yanıtı; `map` `null` döndüren öğe listeden düşer. */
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

/** Gateway üzerinden content-service kökü (`/api/v1/content/**`). */
const base = "/api/v1/content";

/** Kategori kataloğu yanıtı; kod, grup ve iki dildeki adı eksik olan girdi elenir. */
function toCategories(response: unknown): Category[] {
  return list(response).flatMap((item) => {
    const raw = record(item);
    const code = text(raw.code);
    const kind = oneOf(raw.kind, CATEGORY_KINDS);
    const nameTr = text(raw.nameTr);
    const nameEn = text(raw.nameEn);
    return code && kind && nameTr && nameEn ? [{ code, kind, nameTr, nameEn }] : [];
  });
}

/**
 * Sabit kategori kataloğu (platform, konu, oyun türü). Sayfa ömrü boyunca TEK istek: aynı ekranda birden çok bileşen
 * (editör, akış süzgeci, kartlar) aynı anda isteyince ikinci istek atılmaz (ölçüm: editör açılışında iki kez isteniyordu).
 * Hata önbelleğe yazılmaz; sonraki çağrı yeniden dener. Çağıranın iptali ortak isteği iptal etmez, yalnız onu bırakır.
 */
let categoriesRequest: Promise<Category[]> | null = null;

export function fetchCategories(signal?: AbortSignal): Promise<Category[]> {
  categoriesRequest ??= contentGet<unknown>(`${base}/categories`).then(toCategories, (error: unknown) => {
    categoriesRequest = null;
    throw error;
  });
  const shared = categoriesRequest;
  if (!signal) return shared;
  return new Promise<Category[]>((resolve, reject) => {
    if (signal.aborted) return reject(new DOMException("Aborted", "AbortError"));
    signal.addEventListener("abort", () => reject(new DOMException("Aborted", "AbortError")), { once: true });
    shared.then(resolve, reject);
  });
}

/** Yalnız testler: ortak kategori önbelleğini sıfırlar. */
export function resetCategoryCache() {
  categoriesRequest = null;
}

/** Herkese açık akış sorgusu; parametreler `content-query.ts` içinde doğrulanmış olarak üretilir. */
export async function fetchFeed(query: URLSearchParams, signal?: AbortSignal): Promise<Page<ContentCard>> {
  return toPage(await contentGet<unknown>(`${base}/contents?${query}`, signal), toCard);
}

/** Tek içerik detayı. `locale` verilirse o dildeki metin istenir; `null` ise parametre gönderilmez (düzenleme için ana dil). */
export async function fetchContent(contentId: string, locale: ContentLocale | null, signal?: AbortSignal): Promise<ContentDetail> {
  const query = locale ? `?locale=${locale}` : "";
  return toDetail(await contentGet<unknown>(`${base}/contents/${contentId}${query}`, signal));
}

type ManagedQuery = { scope: "OWN" | "OFFICIAL"; status: ContentStatus | ""; type: ContentType | ""; locale: ContentLocale };

/** Yönetim listesi (`GET /me/contents`): kapsam kendi içeriği ya da resmî duyurular; boş durum/tür süzgeci gönderilmez. */
export async function fetchManaged(query: ManagedQuery, cursor: string | null, signal?: AbortSignal): Promise<Page<ManagedCard>> {
  const params = new URLSearchParams({ scope: query.scope, locale: query.locale, limit: String(LIMITS.managedPageSize) });
  if (query.status) params.set("status", query.status);
  if (query.type) params.set("type", query.type);
  if (cursor) params.set("cursor", cursor);
  return toPage(await contentGet<unknown>(`${base}/me/contents?${params}`, signal), toManaged);
}

/**
 * Haber Paylaş açılışı: kullanıcının en son kaydettiği kendi taslağı (yoksa `null`; sunucu 204 döner). Başkasının taslağı
 * hiçbir koşulda dönmez; resmî duyuru taslağı yalnız yöneticiye.
 */
export async function fetchLatestDraft(type: "NEWS" | "ANNOUNCEMENT", signal?: AbortSignal): Promise<ContentDetail | null> {
  const response = await contentGet<unknown>(`${base}/me/contents/latest-draft?type=${type}`, signal);
  return response === undefined || response === null ? null : toDetail(response);
}

/** Admin moderasyon kuyruğunun hedef önizlemesi (yalnız MODERATOR/ADMIN). Kaldırılmış hedefin metni de döner. */
export type ModerationTarget = {
  targetType: "NEWS" | "NEWS_COMMENT";
  targetId: string;
  contentId: string;
  contentType: ContentType | null;
  title: string | null;
  body: string | null;
  status: string | null;
};

/** Admin moderasyon kuyruğu için hedefin metin önizlemesi; içerik kimliği geçersizse hata fırlatır. */
export async function fetchModerationTarget(targetType: "NEWS" | "NEWS_COMMENT", targetId: string, signal?: AbortSignal): Promise<ModerationTarget> {
  const raw = record(await contentGet<unknown>(`${base}/moderation/targets/${targetType}/${targetId}`, signal));
  const contentId = raw.contentId;
  if (!isUuid(contentId)) throw new Error("Invalid moderation target");
  return {
    targetType,
    targetId,
    contentId,
    contentType: oneOf(raw.contentType, ["NEWS", "ANNOUNCEMENT"] as const),
    title: text(raw.title),
    body: text(raw.body),
    status: text(raw.status)
  };
}

/* ---------------------------------- Yazma ---------------------------------- */

/*
 * Bütün yazma uçları `contentSend` / `contentUpload` üzerinden gider (CSRF başlığı orada eklenir). Yetki ve sahiplik kararı
 * sunucudadır; yanıtlar `toDetail` ile doğrulanıp içerik detayı olarak döner, ekran sunucunun güncel hâlini gösterir.
 */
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

/** Taslağı ya da içeriği siler (sunucu kuralları: yalnız sahibi/yetkili; yanıt gövdesi yoktur). */
export const deleteContent = (contentId: string) => contentSend<void>(contentPath(contentId), "DELETE");
export const publishContent = (contentId: string) => send(`${contentPath(contentId)}/publish`, "POST");
export const featureContent = (contentId: string) => send(`${contentPath(contentId)}/featured`, "PUT");
export const unfeatureContent = (contentId: string) => send(`${contentPath(contentId)}/featured`, "DELETE");

/** İkinci dildeki metni yazar (başlık kırpılır; özet ve gövde olduğu gibi gider). */
export const putTranslation = (contentId: string, locale: ContentLocale, value: LocaleText) =>
  send(`${contentPath(contentId)}/translations/${locale}`, "PUT", { title: value.title.trim(), summary: value.summary, body: value.body });
export const deleteTranslation = (contentId: string, locale: ContentLocale) =>
  send(`${contentPath(contentId)}/translations/${locale}`, "DELETE");

/** Kategori listesini bütünüyle değiştirir (kampanya kategorisi kampanya ucundan yönetilir, burada gönderilmez). */
export const replaceCategories = (contentId: string, categories: readonly string[]) =>
  send(`${contentPath(contentId)}/categories`, "PUT", { categories });
/** Kaynak listesini bütünüyle değiştirir: ad kırpılır; bağlantı ve tarih yalnız doluysa gönderilir. */
export const replaceSources = (contentId: string, sources: readonly ContentSource[]) =>
  send(`${contentPath(contentId)}/sources`, "PUT", {
    sources: sources.map((source) => ({
      title: source.title?.trim() ?? null,
      ...(source.url?.trim() ? { url: source.url.trim() } : {}),
      ...(source.date ? { date: source.date } : {})
    }))
  });

/** Kaynağın orijinal yayın tarihi (haber başına tek tarih, V202); `null` tarihi temizler. */
export const replacePublicationDate = (contentId: string, date: string | null) =>
  send(`${contentPath(contentId)}/publication-date`, "PUT", { date });

/** Haberi bir oyuna bağlar / bağı kaldırır (oyunun varlığını content-service Game Service'te doğrular, yoksa 422). */
export const linkGame = (contentId: string, gameId: string) => send(`${contentPath(contentId)}/game`, "PUT", { gameId });
export const unlinkGame = (contentId: string) => send(`${contentPath(contentId)}/game`, "DELETE");
/** Resmî duyuruyu bir etkinliğe bağlar / bağı kaldırır (yalnız yönetici; etkinlik doğrulaması sunucuda). */
export const linkEvent = (contentId: string, eventId: string) => send(`${contentPath(contentId)}/event`, "PUT", { eventId });
export const unlinkEvent = (contentId: string) => send(`${contentPath(contentId)}/event`, "DELETE");

/** Kampanya: tarihler ISO-8601 anı (UTC) olarak gönderilir; başlangıç isteğe bağlıdır. */
export const scheduleCampaign = (contentId: string, startsAt: string | null, endsAt: string) =>
  send(`${contentPath(contentId)}/campaign`, "PUT", startsAt ? { startsAt, endsAt } : { endsAt });
export const removeCampaign = (contentId: string) => send(`${contentPath(contentId)}/campaign`, "DELETE");

/** Görsel yükler (`multipart/form-data`); sunucu görseli yeniden kodlar ve geçerli kaydı döner, geçersiz yanıt hata sayılır. */
export async function uploadImage(contentId: string, file: File, alt: { altTr?: string; altEn?: string }): Promise<ContentImage> {
  const [image] = toImage(await contentUpload<unknown>(`${contentPath(contentId)}/images`, file, alt));
  if (!image) throw new Error("CONTENT_RESPONSE_INVALID");
  return image;
}

export const deleteImage = (contentId: string, imageId: string) =>
  contentSend<void>(`${contentPath(contentId)}/images/${imageId}`, "DELETE");

/* --------------------------------- Oy ve yorum --------------------------------- */

/** Oy ucunun yanıtı; içerik kimliği geçersizse hata fırlatılır, skor yoksa yukarı − aşağı olarak hesaplanır. */
function toVoteState(value: unknown): VoteState {
  const raw = record(value);
  if (!isUuid(raw.contentId)) throw new Error("CONTENT_RESPONSE_INVALID");
  const upvoteCount = count(raw.upvoteCount);
  const downvoteCount = count(raw.downvoteCount);
  return {
    contentId: raw.contentId,
    myVote: oneOf(raw.myVote, VOTES),
    upvoteCount,
    downvoteCount,
    score: typeof raw.score === "number" ? raw.score : upvoteCount - downvoteCount
  };
}

/** Oy ver ya da yönünü değiştir (kişi başı tek oy; aynı oy tekrarı sayacı artırmaz). */
export async function voteContent(contentId: string, vote: VoteDirection): Promise<VoteState> {
  return toVoteState(await contentSend<unknown>(`${contentPath(contentId)}/vote`, "PUT", { vote }));
}

/** Oyu geri al (yoksa etkisiz). */
export async function clearContentVote(contentId: string): Promise<VoteState> {
  return toVoteState(await contentSend<unknown>(`${contentPath(contentId)}/vote`, "DELETE"));
}

const COMMENT_STATUSES = ["VISIBLE", "DELETED", "REMOVED"] as const;

/**
 * Yorum kaydı. Silinmiş ya da kaldırılmış yorumun metni ve yazarı arayüze taşınmaz (yanıtı varsa yer tutucu olarak kalır).
 */
function toComment(value: unknown): NewsComment | null {
  const raw = record(value);
  const status = oneOf(raw.status, COMMENT_STATUSES);
  const createdAt = text(raw.createdAt);
  if (!isUuid(raw.id) || !isUuid(raw.contentId) || !status || !createdAt) return null;
  return {
    id: raw.id,
    contentId: raw.contentId,
    parentId: uuidOrNull(raw.parentId),
    authorId: status === "VISIBLE" ? uuidOrNull(raw.authorId) : null,
    body: status === "VISIBLE" ? text(raw.body) : null,
    status,
    createdAt
  };
}

/** Yorum sayfası (en eskiden yeniye); sayfa yanıtıyla birlikte içeriğin güncel yorum sayısı da gelir. */
export async function fetchComments(contentId: string, cursor: string | null, signal?: AbortSignal): Promise<CommentPage> {
  const params = new URLSearchParams({ limit: String(LIMITS.commentPageSize) });
  if (cursor) params.set("cursor", cursor);
  const response = await contentGet<unknown>(`${contentPath(contentId)}/comments?${params}`, signal);
  const page = toPage(response, toComment);
  return { ...page, commentCount: count(record(response).commentCount) };
}

/** Yorum ya da (`parentId` ile) yanıt ekler; sunucu yanıtı doğrulanır, geçersizse hata sayılır. */
export async function createComment(contentId: string, body: string, parentId: string | null): Promise<NewsComment> {
  const comment = toComment(await contentSend<unknown>(`${contentPath(contentId)}/comments`, "POST", parentId ? { body, parentId } : { body }));
  if (!comment) throw new Error("CONTENT_RESPONSE_INVALID");
  return comment;
}

/** Yorumu siler (yazarı kendisi ya da moderatör/yönetici; karar sunucuda). */
export const deleteComment = (contentId: string, commentId: string) =>
  contentSend<void>(`${contentPath(contentId)}/comments/${commentId}`, "DELETE");

/** Haber raporu (gerekçe Community rapor gerekçeleriyle aynı liste). 409 zaten raporlandı, 422 kendi içeriğin, 429 sınır. */
export const reportContent = (contentId: string, reason: string, detail: string) =>
  contentSend<unknown>(`${contentPath(contentId)}/reports`, "POST", detail ? { reason, detail } : { reason });

/** Haber yorumu raporu. */
export const reportNewsComment = (contentId: string, commentId: string, reason: string, detail: string) =>
  contentSend<unknown>(`${contentPath(contentId)}/comments/${commentId}/reports`, "POST", detail ? { reason, detail } : { reason });

/* ----------------------- Diğer servisler (yalnız okuma) ----------------------- */

// Kullanıcı medya yolu: 32 karakterlik onaltılık ad, isteğe bağlı `-s` (küçük boy) ve izinli uzantı.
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
  const ids = [...new Set(userIds)].filter((id) => isUuid(id) && id !== DELETED_ACCOUNT_ID).slice(0, LIMITS.batchIds);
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

/** Oyun kartı; yalnız https kapak adresi kabul edilir. Kimlik ya da ad yoksa kayıt elenir. */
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
  const ids = [...new Set(gameIds)].filter(isUuid).slice(0, LIMITS.batchIds);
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
  const query = new URLSearchParams({ q: q.trim(), size: String(LIMITS.gameSearchSize) });
  const response = record(
    await apiRequest<unknown>(`/api/v1/game/games/search?${query}`, { signal, cache: "no-store", headers: { Accept: "application/json" } })
  );
  return list(response.items).flatMap((item) => toGameCard(record(item).game));
}

/** Etkinlik özeti; kimlik, ad, tarihler ya da durum eksikse kayıt elenir. */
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
  const query = new URLSearchParams({ size: String(LIMITS.eventSearchSize) });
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
