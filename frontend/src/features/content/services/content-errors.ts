import { ApiHttpError } from "@/shared/lib/api/client";

/**
 * Hatanın hangi kullanıcı eyleminde oluştuğu. Sunucu metni (`detail`) arayüze taşınmaz (ortak istemci onu bilerek okumaz);
 * content-service 409/422/503 alt türlerini yalnız metinle ayırdığı için anlam, isteği yapan işlemin bağlamından çıkarılır.
 */
export type ContentOperation =
  | "load"
  | "create"
  | "save"
  | "publish"
  | "delete"
  | "image"
  | "feature"
  | "game"
  | "event"
  | "campaign"
  | "vote"
  | "comment";

/** Hata mesajı anahtarı (`Content.errors.<anahtar>`); durum kodu ve işlem bağlamından `errorKeyOf` ile seçilir. */
type ContentErrorKey =
  | "network"
  | "validation"
  | "unauthorized"
  | "forbidden"
  | "notFound"
  | "conflict"
  | "conflictCreate"
  | "conflictSave"
  | "conflictPublish"
  | "conflictDelete"
  | "notInteractive"
  | "imageLimit"
  | "notPublished"
  | "tooLarge"
  | "unsupportedMedia"
  | "publishRules"
  | "imageInvalid"
  | "gameUnavailable"
  | "eventNotLinkable"
  | "imageRejected"
  | "moderationUnavailable"
  | "unprocessable"
  | "rateLimited"
  | "quotaReached"
  | "gameServiceDown"
  | "eventServiceDown"
  | "imageBusy"
  | "unavailable"
  | "server";

// 409 Conflict: işleme göre anlam (örn. yayımlama çakışması ile görsel sınırı farklı mesajdır).
const CONFLICT: Partial<Record<ContentOperation, ContentErrorKey>> = {
  create: "conflictCreate",
  save: "conflictSave",
  publish: "conflictPublish",
  delete: "conflictDelete",
  image: "imageLimit",
  feature: "notPublished",
  // Yayımlanmamış (taslak/kaldırılmış) habere oy ve yorum verilemez (InteractionNotAllowedException).
  vote: "notInteractive",
  comment: "notInteractive"
};

// 422: işlemin iş kuralı reddi (yayın kuralları, görsel geçersizliği, oyun/etkinlik bağlanamaması).
const UNPROCESSABLE: Partial<Record<ContentOperation, ContentErrorKey>> = {
  save: "publishRules",
  publish: "publishRules",
  image: "imageInvalid",
  game: "gameUnavailable",
  event: "eventNotLinkable"
};

// 502/503/504: bağlı servis (Game, Event, görsel işleme) yanıt vermiyorsa o servise özel mesaj.
const UNAVAILABLE: Partial<Record<ContentOperation, ContentErrorKey>> = {
  game: "gameServiceDown",
  event: "eventServiceDown",
  image: "imageBusy"
};

/**
 * Hatadan mesaj anahtarı seçer. `ApiHttpError` olmayan hata (ağ kopması, ayrıştırma) "network" sayılır; HTTP durumu
 * işlem bağlamıyla birlikte yorumlanır (tablolar yukarıda). Tanınmayan 4xx "validation", 5xx "server" olur.
 */
export function errorKeyOf(error: unknown, operation: ContentOperation = "load"): ContentErrorKey {
  if (!(error instanceof ApiHttpError)) return "network";
  if (error.code === "IMAGE_REJECTED") return "imageRejected";
  if (error.code === "IMAGE_MODERATION_UNAVAILABLE") return "moderationUnavailable";
  switch (error.status) {
    case 400:
      return "validation";
    case 401:
      return "unauthorized";
    case 403:
      return "forbidden";
    case 404:
      return "notFound";
    case 409:
      return CONFLICT[operation] ?? "conflict";
    case 413:
      return "tooLarge";
    case 415:
      return "unsupportedMedia";
    case 422:
      return UNPROCESSABLE[operation] ?? "unprocessable";
    case 429:
      // Saatlik oluşturma kotası 1 saatlik Retry-After ile döner; kısa süreli yazma sınırından ayrı anlatılır.
      return operation === "create" && (error.retryAfterSeconds ?? 0) >= 3600 ? "quotaReached" : "rateLimited";
    case 502:
    case 503:
    case 504:
      return UNAVAILABLE[operation] ?? "unavailable";
    default:
      return error.status >= 500 ? "server" : "validation";
  }
}

/** HTTP durum kodu; HTTP hatası değilse 0 (çağıran 404/403 gibi durumları ayırmak için kullanır). */
export function statusOf(error: unknown): number {
  return error instanceof ApiHttpError ? error.status : 0;
}

/** Sunucunun `Retry-After` süresi (saniye); yoksa ya da HTTP hatası değilse `undefined`. */
export function retryAfterOf(error: unknown): number | undefined {
  return error instanceof ApiHttpError ? error.retryAfterSeconds : undefined;
}

/** İstek iptali (sayfa değişti) hata değildir. */
export function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}
