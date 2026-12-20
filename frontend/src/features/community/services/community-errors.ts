import { ApiHttpError } from "@/shared/lib/api/client";

/** `Community.errors.<key>` mesaj anahtarları. Sunucu metni arayüze taşınmaz; yalnız durum kodu eşlenir. */
export type CommunityErrorKey =
  | "network"
  | "validation"
  | "unauthorized"
  | "forbidden"
  | "notFound"
  | "conflict"
  | "tooLarge"
  | "unsupportedMedia"
  | "imageRejected"
  | "moderationUnavailable"
  | "unprocessable"
  | "rateLimited"
  | "unavailable"
  | "server";

/** HTTP durum kodu → mesaj anahtarı. */
const BY_STATUS: Readonly<Record<number, CommunityErrorKey>> = {
  400: "validation",
  401: "unauthorized",
  403: "forbidden",
  404: "notFound",
  409: "conflict",
  413: "tooLarge",
  415: "unsupportedMedia",
  422: "unprocessable",
  429: "rateLimited",
  502: "unavailable",
  503: "unavailable",
  504: "unavailable"
};

/**
 * Hatayı `Community.errors.<anahtar>` mesajına eşler: HTTP durum koduna göre (`BY_STATUS`); eşlenmemiş 5xx `server`,
 * eşlenmemiş diğer kodlar `validation`, HTTP olmayan hatalar (bağlantı kopması vb.) `network` olur.
 */
export function errorKeyOf(error: unknown): CommunityErrorKey {
  if (error instanceof ApiHttpError) {
    if (error.code === "IMAGE_REJECTED") return "imageRejected";
    if (error.code === "IMAGE_MODERATION_UNAVAILABLE") return "moderationUnavailable";
    return BY_STATUS[error.status] ?? (error.status >= 500 ? "server" : "validation");
  }
  return "network";
}

/** Hatanın HTTP durum kodu; HTTP hatası değilse 0. */
export function statusOf(error: unknown): number {
  return error instanceof ApiHttpError ? error.status : 0;
}

/** İstek iptali (sayfa değişti) hata değildir. */
export function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}
