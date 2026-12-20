import { apiRequest } from "@/shared/lib/api/client";
import type {
  ActivityPage,
  ComputerType,
  FriendsPage,
  HardwareSummary,
  LibraryStats,
  MyHardwareReview,
  MyListing,
  MyNews,
  MyParticipation,
  MyReview,
  PerformanceSummary,
  RecentPost
} from "../types/activity.types";
import { userRequest } from "./user-http";

/**
 * Profil sekmelerinin okuduğu diğer servis uçları (Library, Social, Community, Content, Review, Hardware, LFP, Event,
 * Performance). Okumalar ortak `apiRequest` üzerinden gider (oturum yenilemesi dahil). Yanıtlar savunmacı okunur; eksik/bozuk
 * alan 0 ya da `null` olur, bilinmeyen alan yok sayılır. Başka özelliklerin servis dosyaları içe aktarılmaz: her uç burada küçük
 * bir okuyucuyla durur. Yazma yalnız sahibinin kendi gönderi, haber ve incelemesini silmesidir (CSRF'li `userRequest`).
 */

function record(value: unknown): Record<string, unknown> {
  return typeof value === "object" && value !== null ? (value as Record<string, unknown>) : {};
}

/** Negatif olmayan sonlu sayı; değilse 0. */
function count(value: unknown): number {
  return typeof value === "number" && Number.isFinite(value) && value >= 0 ? value : 0;
}

/** Sonlu sayı; değilse `null`. */
function numberOrNull(value: unknown): number | null {
  return typeof value === "number" && Number.isFinite(value) ? value : null;
}

/** Boş olmayan metin; değilse `null`. */
function text(value: unknown): string | null {
  return typeof value === "string" && value.trim() !== "" ? value : null;
}

/** Okunabilir tarih dizesi; değilse `null`. */
function date(value: unknown): string | null {
  return typeof value === "string" && !Number.isNaN(Date.parse(value)) ? value : null;
}

/** Dizi; değilse boş dizi. */
function list(value: unknown): unknown[] {
  return Array.isArray(value) ? value : [];
}

/** İnceleme puanının en yüksek değeri; 0–5 dışındaki değer gösterilmez. */
const RATING_MAX = 5;

/** Kimlik (UUID) biçimi; uymayan kimlikli kayıt yok sayılır. */
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Kendi koleksiyonunun sayıları. */
export async function getLibraryStats(signal?: AbortSignal): Promise<LibraryStats> {
  const r = record(await apiRequest<unknown>("/api/v1/library/entries/statistics", { signal }));
  return { total: count(r.totalGames), favorite: count(r.favoriteGames), completed: count(r.completedGames) };
}

/** Arkadaş listesinin ilk sayfasında istenen kayıt sayısı. */
export const FRIENDS_LIMIT = 50;

/** Kendi arkadaş listenin ilk sayfası (en yeni arkadaşlık önce). Toplam sayı verilmez, yalnız "daha var" bilgisi. */
export async function getFriends(signal?: AbortSignal): Promise<FriendsPage> {
  const r = record(await apiRequest<unknown>(`/api/v1/social/friends?limit=${FRIENDS_LIMIT}`, { signal }));
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    return typeof item.friendId === "string" && UUID.test(item.friendId)
      ? [{ friendId: item.friendId, since: date(item.since) }]
      : [];
  });
  return { items, hasMore: typeof r.nextCursor === "string" && r.nextCursor !== "" };
}

/** Profilde gösterilen son gönderi sayısı. */
export const RECENT_POSTS_LIMIT = 5;

/** Bir oyuncunun son herkese açık gönderileri (kendi hesabında moderasyonla gizlenenler de gelir ve işaretlenir). */
export async function getRecentPosts(userId: string, signal?: AbortSignal): Promise<RecentPost[]> {
  if (!UUID.test(userId)) {
    return [];
  }
  const r = record(
    await apiRequest<unknown>(`/api/v1/community/users/${userId}/posts?limit=${RECENT_POSTS_LIMIT}&sort=NEWEST`, { signal })
  );
  return list(r.items).flatMap((raw) => {
    const item = record(raw);
    if (typeof item.id !== "string" || !UUID.test(item.id) || item.status === "DELETED") {
      return [];
    }
    return [
      {
        id: item.id,
        title: text(item.title),
        body: text(item.body),
        createdAt: date(item.createdAt),
        likeCount: count(item.likeCount),
        commentCount: count(item.commentCount),
        isRepost: item.repostOf !== null && item.repostOf !== undefined,
        hidden: item.status === "HIDDEN"
      }
    ];
  });
}

/** Aktivite sekmesinde her türden gösterilen en yeni kayıt sayısı; tamamı sahibinin yönetim sayfasındadır. */
export const ACTIVITY_LIMIT = 5;

/** Değer izin verilen listede ise döner; değilse `null`. */
function oneOf<T extends string>(value: unknown, allowed: readonly T[]): T | null {
  return typeof value === "string" && (allowed as readonly string[]).includes(value) ? (value as T) : null;
}

/** Geçerli UUID ise döner; değilse `null`. */
function uuid(value: unknown): string | null {
  return typeof value === "string" && UUID.test(value) ? value : null;
}

/** Toplam sayı: negatif olmayan sonlu sayı; bilinmiyorsa `null` (0 uydurulmaz). */
function totalOrNull(value: unknown): number | null {
  return typeof value === "number" && Number.isFinite(value) && value >= 0 ? value : null;
}

/** Kendi haber ve içeriklerin (Content), yeniden eskiye. Toplam sayı verilmez. */
export async function getMyNews(signal?: AbortSignal): Promise<ActivityPage<MyNews>> {
  const r = record(await apiRequest<unknown>(`/api/v1/content/me/contents?limit=${ACTIVITY_LIMIT}`, { signal }));
  const statuses = ["DRAFT", "PUBLISHED", "REMOVED", "ARCHIVED"] as const;
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    const id = uuid(item.id);
    const status = oneOf(item.status, statuses);
    return id && status
      ? [{ id, title: text(item.title), summary: text(item.summary), status, createdAt: date(item.createdAt) }]
      : [];
  });
  return { items, total: null };
}

/** Kendi oyun incelemelerin (Review), yeniden eskiye; toplam `totalElements`. */
export async function getMyReviews(signal?: AbortSignal): Promise<ActivityPage<MyReview>> {
  const r = record(await apiRequest<unknown>(`/api/v1/review/reviews/mine?page=0&size=${ACTIVITY_LIMIT}`, { signal }));
  const statuses = ["VISIBLE", "HIDDEN", "ARCHIVED"] as const;
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    const id = uuid(item.id);
    const gameId = uuid(item.gameId);
    const status = oneOf(item.status, statuses);
    const version = typeof item.version === "number" && Number.isInteger(item.version) ? item.version : null;
    return id && gameId && status && version !== null
      ? [{ id, gameId, body: text(item.body), status, version, createdAt: date(item.createdAt) }]
      : [];
  });
  return { items, total: totalOrNull(r.totalElements) };
}

/** Hardware listesi eskiden yeniye sıralıdır; en yeni kayıtları görmek için bir sayfa en çok bu kadar okunur. */
const HARDWARE_REVIEW_WINDOW = 100;

/** Kendi donanım yorumların (Hardware), yeniden eskiye çevrilmiş; toplam `totalElements`. */
export async function getMyHardwareReviews(signal?: AbortSignal): Promise<ActivityPage<MyHardwareReview>> {
  const r = record(
    await apiRequest<unknown>(`/api/v1/hardware/reviews/mine?page=0&size=${HARDWARE_REVIEW_WINDOW}`, { signal })
  );
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    const id = uuid(item.id);
    const productId = uuid(item.productId);
    if (!id || !productId || item.status === "DELETED") {
      return [];
    }
    const rating = numberOrNull(item.rating);
    return [
      {
        id,
        productId,
        body: text(item.body),
        rating: rating !== null && rating >= 0 && rating <= RATING_MAX ? rating : null,
        hidden: item.status === "HIDDEN",
        createdAt: date(item.createdAt)
      }
    ];
  });
  return { items: items.reverse().slice(0, ACTIVITY_LIMIT), total: totalOrNull(r.totalElements) };
}

/** Kendi takım ilanların (LFP), en yeni önce. Toplam sayı verilmez. */
export async function getMyListings(signal?: AbortSignal): Promise<ActivityPage<MyListing>> {
  const r = record(await apiRequest<unknown>(`/api/v1/lfp/listings/mine?limit=${ACTIVITY_LIMIT}`, { signal }));
  const statuses = ["OPEN", "CLOSED", "EXPIRED"] as const;
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    const id = uuid(item.id);
    const status = oneOf(item.status, statuses);
    return id && status
      ? [{ id, gameTitle: text(item.gameTitle), description: text(item.description), status, createdAt: date(item.createdAt) }]
      : [];
  });
  return { items, total: null };
}

/** Katıldığın etkinlikler (Event), en yeni kayıt önce; toplam `totalItems`. */
export async function getMyParticipations(signal?: AbortSignal): Promise<ActivityPage<MyParticipation>> {
  const r = record(
    await apiRequest<unknown>(`/api/v1/event/me/participations?eventState=ALL&page=0&size=${ACTIVITY_LIMIT}`, { signal })
  );
  const items = list(r.items).flatMap((raw) => {
    const item = record(raw);
    const event = record(item.event);
    const id = uuid(item.participationId);
    const eventId = uuid(event.id);
    if (!id || !eventId) {
      return [];
    }
    const cancelled =
      item.status === "CANCELLED_BY_USER" || item.status === "CANCELLED_BY_EVENT" || event.status === "CANCELLED";
    return [{ id, eventId, title: text(event.title), startsAt: date(event.startsAt), cancelled }];
  });
  return { items, total: totalOrNull(r.totalItems) };
}

/** Kendi gönderini siler (Community; yumuşak silme). */
export async function deleteMyPost(postId: string): Promise<void> {
  await userRequest<void>(`/api/v1/community/posts/${encodeURIComponent(postId)}`, { method: "DELETE" });
}

/** Kendi haberini ya da içeriğini siler (Content). Moderatörce kaldırılmış içerik silinemez (409). */
export async function deleteMyNews(contentId: string): Promise<void> {
  await userRequest<void>(`/api/v1/content/contents/${encodeURIComponent(contentId)}`, { method: "DELETE" });
}

/** Kendi incelemeni siler (Review). `version` güncel değilse 409 döner; arşivlenmiş inceleme silinemez (403). */
export async function deleteMyReview(reviewId: string, version: number): Promise<void> {
  await userRequest<void>(`/api/v1/review/reviews/${encodeURIComponent(reviewId)}?version=${version}`, {
    method: "DELETE"
  });
}

/** Sunucudan kabul edilen bilgisayar türleri; başkası yok sayılır. */
const computerTypes: readonly ComputerType[] = ["DESKTOP", "LAPTOP", "OTHER"];

/** Kayıtlı bilgisayarlarının özeti (Hardware). */
export async function getHardwareSummary(signal?: AbortSignal): Promise<HardwareSummary> {
  const r = record(await apiRequest<unknown>("/api/v1/hardware/profiles/statistics", { signal }));
  const byType = record(r.profilesByDeviceType);
  return {
    computers: count(r.totalProfiles),
    byType: Object.fromEntries(
      computerTypes.filter((type) => count(byType[type]) > 0).map((type) => [type, count(byType[type])])
    ),
    componentUnits: count(r.totalComponentUnits),
    ramGb: count(r.recordedRamCapacityGb),
    ramUnitsWithoutCapacity: count(r.ramUnitsWithoutCapacity),
    storageGb: count(r.recordedStorageCapacityGb),
    storageUnitsWithoutCapacity: count(r.storageUnitsWithoutCapacity)
  };
}

/** Kendi oyun performansı özetin (yalnız sahibine açık). */
export async function getPerformanceSummary(signal?: AbortSignal): Promise<PerformanceSummary> {
  const r = record(await apiRequest<unknown>("/api/v1/performance/stats", { signal }));
  return {
    sessions: count(r.sessionCount),
    samples: count(r.sampleCount),
    metrics: list(r.metrics).flatMap((raw) => {
      const item = record(raw);
      return typeof item.metric === "string" && item.metric !== ""
        ? [
            {
              metric: item.metric,
              unit: text(item.unit),
              sessions: count(item.sessionCount),
              average: numberOrNull(item.avg),
              min: numberOrNull(item.min),
              max: numberOrNull(item.max)
            }
          ]
        : [];
    })
  };
}
