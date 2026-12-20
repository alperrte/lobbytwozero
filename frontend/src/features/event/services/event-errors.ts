import { ApiHttpError } from "@/shared/lib/api/client";

/**
 * `Event.errors.<key>` mesaj anahtarları. Sunucu metni (`detail`) arayüze taşınmaz. Event 409/422/503 alt türlerini `code`
 * alanında taşır (ortak istemci yalnız onu okur); kodsuz yanıtlarda anlam isteği yapan işlemin bağlamından çıkarılır.
 */
export type EventOperation = "load" | "list" | "calendar" | "create" | "update" | "cancel" | "join" | "leave" | "participants" | "poll" | "vote" | "history";

/** Sunucunun `code` alanında gönderdiği ve ayrı metni olan durumlar. */
const CODED = [
  "ALREADY_JOINED",
  "EVENT_NOT_OPEN",
  "EVENT_FULL",
  "ORGANIZER_CANNOT_JOIN",
  "EVENT_ALREADY_STARTED",
  "EVENT_ENDED",
  "EVENT_CANCELLED",
  "CAPACITY_BELOW_PARTICIPANTS",
  "GAME_IDENTITY_OPERATION_IN_PROGRESS",
  "GAME_IDENTITY_COORDINATION_UNAVAILABLE",
  "GAME_SEARCH_TOO_BROAD",
  "CALENDAR_TOO_BUSY",
  "NOT_A_POLL_EVENT",
  "POLL_LOCKED",
  "VOTING_NOT_OPEN",
  "POLL_OPTIONS_NOT_UNIQUE",
  "INVALID_POLL_OPTION"
] as const;
type EventErrorCode = (typeof CODED)[number];

type EventErrorKey =
  | EventErrorCode
  | "network"
  | "validation"
  | "unauthorized"
  | "forbidden"
  | "forbiddenManage"
  | "forbiddenParticipants"
  | "notFound"
  | "pollNotFound"
  | "notJoined"
  | "conflict"
  | "gameUnavailable"
  | "unprocessable"
  | "rateLimited"
  | "unavailable"
  | "notSupported"
  | "server";

const FORBIDDEN: Partial<Record<EventOperation, EventErrorKey>> = {
  update: "forbiddenManage",
  cancel: "forbiddenManage",
  poll: "forbiddenManage",
  participants: "forbiddenParticipants"
};

/** İş kuralı kodunu yalnız ortak HTTP istemcisinin tanıdığı hatalardan okur. */
export function codeOf(error: unknown): string | undefined {
  return error instanceof ApiHttpError ? error.code : undefined;
}

/** Önce bilinen iş kuralı kodunu kullanır. Diğer hatalarda HTTP durumunu yapılan işleme göre yorumlar. */
export function errorKeyOf(error: unknown, operation: EventOperation = "load"): EventErrorKey {
  if (!(error instanceof ApiHttpError)) return "network";
  const code = error.code;
  if (code && (CODED as readonly string[]).includes(code)) return code as EventErrorCode;
  switch (error.status) {
    case 400:
      // Takvim ve geçmişte alanları kullanıcı yazmaz: 400 "alanları kontrol et" değil, beklenmeyen hatadır.
      return operation === "calendar" || operation === "history" ? "server" : "validation";
    case 401:
      return "unauthorized";
    case 403:
      return FORBIDDEN[operation] ?? "forbidden";
    case 404:
      if (operation === "leave") return "notJoined";
      if (operation === "poll" || operation === "vote") return "pollNotFound";
      // Koleksiyon uçlarında sözleşmede 404 yoktur; gelirse uç bu ortamda kullanılamıyordur (ör. eski dağıtım).
      if (operation === "list" || operation === "calendar" || operation === "history") return "notSupported";
      return "notFound";
    case 405:
    case 501:
      // Uç bu dağıtımda yok ya da yöntem desteklenmiyor: "alanları kontrol et" demek yanıltıcı olur.
      return "notSupported";
    case 409:
      return "conflict";
    case 422:
      return operation === "create" || operation === "update" ? "gameUnavailable" : "unprocessable";
    case 429:
      return "rateLimited";
    case 502:
    case 503:
    case 504:
      return "unavailable";
    default:
      return error.status >= 500 ? "server" : "validation";
  }
}

/** HTTP yanıtı alınamayan hataları durum kodlarından ayırmak için sıfır döner. */
export function statusOf(error: unknown): number {
  return error instanceof ApiHttpError ? error.status : 0;
}

/** Hız sınırı mesajında kullanılacak bekleme süresini saniye olarak okur. */
export function retryAfterOf(error: unknown): number | undefined {
  return error instanceof ApiHttpError ? error.retryAfterSeconds : undefined;
}

/** Sunucunun 400 doğrulamasında reddettiği alan adları (`violations[].field`). */
export function invalidFieldsOf(error: unknown): readonly string[] {
  return error instanceof ApiHttpError ? (error.problem?.fields ?? []) : [];
}

/** İstek iptali (sayfa değişti) hata değildir. */
export function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === "AbortError";
}
