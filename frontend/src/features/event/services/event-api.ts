import { apiRequest, apiUrl } from "@/shared/lib/api/client";
import { eventGet, eventSend } from "./event-http";
import {
  DELETED_ACCOUNT_ID,
  DIRECTORY_BATCH_SIZE,
  SEARCH_MAX,
  EVENT_PLATFORMS,
  EVENT_STATUSES,
  EVENT_TYPES,
  PARTICIPATION_STATUSES,
  type EventCalendar,
  type EventDetail,
  type EventPage,
  type EventPlatform,
  type EventPoll,
  type EventSummary,
  type EventType,
  type EventWriteBody,
  type GameCard,
  type HistoryState,
  type MyParticipation,
  type MyParticipationPage,
  type ParticipantPage,
  type UserCard
} from "../types/event.types";

/* ------------------------------ Güvenli ayrıştırma ------------------------------ */

type Raw = Record<string, unknown>;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Rota ve yanıt kimliklerinin UUID biçiminde olduğunu denetler. */
export function isUuid(value: unknown): value is string {
  return typeof value === "string" && UUID.test(value);
}

const record = (value: unknown): Raw => (typeof value === "object" && value !== null ? (value as Raw) : {});
const text = (value: unknown): string | null => (typeof value === "string" ? value : null);
const list = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const countOrNull = (value: unknown): number | null => (typeof value === "number" && Number.isFinite(value) && value >= 0 ? value : null);
const count = (value: unknown): number => countOrNull(value) ?? 0;
const oneOf = <T extends string>(value: unknown, allowed: readonly T[]): T | null =>
  typeof value === "string" && (allowed as readonly string[]).includes(value) ? (value as T) : null;
const isInstant = (value: string | null): value is string => value !== null && !Number.isNaN(Date.parse(value));

/** Kimliği, türü veya zamanları geçersiz satırları eler. Eksik kapasiteyi sıfırdan ayrı tutar. */
export function toSummary(value: unknown): EventSummary | null {
  const raw = record(value);
  const title = text(raw.title);
  const startsAt = text(raw.startsAt);
  const endsAt = text(raw.endsAt);
  const type = oneOf(raw.type, EVENT_TYPES);
  const status = oneOf(raw.status, EVENT_STATUSES);
  if (!isUuid(raw.id) || !title || !isInstant(startsAt) || !isInstant(endsAt) || !type || !status) return null;
  return {
    id: raw.id,
    organizerId: isUuid(raw.organizerId) ? raw.organizerId : null,
    type,
    gameId: isUuid(raw.gameId) ? raw.gameId : null,
    platforms: list(raw.platforms).flatMap((item) => {
      const platform = oneOf(item, EVENT_PLATFORMS);
      return platform ? [platform] : [];
    }),
    title,
    startsAt,
    endsAt,
    status,
    capacity: countOrNull(raw.capacity),
    participantCount: count(raw.participantCount),
    remainingCapacity: countOrNull(raw.remainingCapacity),
    viewerParticipation: oneOf(raw.viewerParticipation, PARTICIPATION_STATUSES),
    joinable: raw.joinable === true
  };
}

/** Liste satırından farklı olarak geçersiz tekil yanıtta ekranın hata durumuna geçmesini sağlar. */
export function toDetail(value: unknown): EventDetail {
  const summary = toSummary(value);
  if (!summary) throw new Error("EVENT_RESPONSE_INVALID");
  const raw = record(value);
  return { ...summary, description: text(raw.description) ?? "", createdAt: text(raw.createdAt) ?? "", updatedAt: text(raw.updatedAt) ?? "" };
}

/** Okunamayan öğeleri atarak geçerli kartların gösterilmesini sağlar. */
function summaries(value: unknown): EventSummary[] {
  return list(value).flatMap((item) => {
    const summary = toSummary(item);
    return summary ? [summary] : [];
  });
}

/** Soru, seçenek ve sonuçları doğrular. İzleyicinin tercihinden oy toplamı türetmez. */
export function toPoll(value: unknown): EventPoll {
  const raw = record(value);
  const question = text(raw.question);
  if (!isUuid(raw.eventId) || !question) throw new Error("POLL_RESPONSE_INVALID");
  const results = raw.results === null || raw.results === undefined ? null : record(raw.results);
  return {
    eventId: raw.eventId,
    question,
    options: list(raw.options).flatMap((item) => {
      const option = record(item);
      const label = text(option.label);
      return isUuid(option.id) && label ? [{ id: option.id, label }] : [];
    }),
    myVoteOptionId: isUuid(raw.myVoteOptionId) ? raw.myVoteOptionId : null,
    votingOpen: raw.votingOpen === true,
    results: results
      ? {
          totalVotes: count(results.totalVotes),
          options: list(results.options).flatMap((item) => {
            const option = record(item);
            return isUuid(option.optionId) ? [{ optionId: option.optionId, votes: count(option.votes) }] : [];
          })
        }
      : null
  };
}

/* ------------------------------ Sorgu ------------------------------ */

export type ListQuery = {
  page?: number;
  size?: number;
  q?: string;
  types?: readonly EventType[];
  platforms?: readonly EventPlatform[];
  gameId?: string;
  /** UTC ISO anı. */
  from?: string;
  to?: string;
};

/** Liste ve takvim filtrelerini API parametrelerine dönüştürür. Boş filtreler isteğe eklenmez. */
export function listParams(query: ListQuery): URLSearchParams {
  const params = new URLSearchParams();
  if (query.page) params.set("page", String(query.page));
  if (query.size) params.set("size", String(query.size));
  const q = query.q?.trim();
  if (q) params.set("q", q.slice(0, SEARCH_MAX));
  for (const type of query.types ?? []) params.append("type", type);
  for (const platform of query.platforms ?? []) params.append("platform", platform);
  if (query.gameId && isUuid(query.gameId)) params.set("gameId", query.gameId);
  if (query.from) params.set("from", query.from);
  if (query.to) params.set("to", query.to);
  return params;
}

const PARTICIPANT_PAGE_SIZE = 50;
const HISTORY_PAGE_SIZE = 20;
const GAME_SEARCH_SIZE = 8;

const eventPath = (eventId: string) => `/api/v1/event/events/${encodeURIComponent(eventId)}` as const;

/* ------------------------------ Etkinlik uçları ------------------------------ */

/** EVT-04/05/06: açık (bitmemiş, iptal edilmemiş) etkinlikler; sıra sabit (`startsAt` artan). */
export async function listEvents(query: ListQuery, signal?: AbortSignal): Promise<EventPage> {
  const params = listParams(query);
  const raw = record(await eventGet<unknown>(`/api/v1/event/events${params.size ? `?${params}` : ""}`, signal));
  return {
    items: summaries(raw.items),
    page: count(raw.page),
    size: count(raw.size),
    totalItems: count(raw.totalItems),
    totalPages: count(raw.totalPages),
    hasNext: raw.hasNext === true
  };
}

/** EVT-07: en çok 62 günlük aralık; aralıkla kesişen yaklaşan ve süren etkinlikler (sayfalanmaz, 200 sınırı). */
export async function fetchCalendar(query: Required<Pick<ListQuery, "from" | "to">> & ListQuery, signal?: AbortSignal): Promise<EventCalendar> {
  const params = listParams({ ...query, page: undefined, size: undefined, q: undefined });
  const raw = record(await eventGet<unknown>(`/api/v1/event/events/calendar?${params}`, signal));
  return { from: text(raw.from) ?? query.from, to: text(raw.to) ?? query.to, items: summaries(raw.items) };
}

/** Detay ekranı ve katılım sonrası yenileme için güncel izleyici bilgisini okur. */
export async function fetchEvent(eventId: string, signal?: AbortSignal): Promise<EventDetail> {
  return toDetail(await eventGet<unknown>(eventPath(eventId), signal));
}

/** Etkinlik formunu gönderir ve yönlendirme için oluşturulan kaydı döner. */
export async function createEvent(body: EventWriteBody, signal?: AbortSignal): Promise<EventDetail> {
  return toDetail(await eventSend<unknown>("/api/v1/event/events", "POST", body, signal));
}

/** Tam yerine koyma: gönderilmeyen oyun/platform/kapasite kaldırılır; `type` gönderilmez. */
export async function updateEvent(eventId: string, body: EventWriteBody, signal?: AbortSignal): Promise<EventDetail> {
  const rest: EventWriteBody = { ...body };
  delete rest.type;
  return toDetail(await eventSend<unknown>(eventPath(eventId), "PUT", rest, signal));
}

/** Düzenleyicinin iptalinden sonra ekranın kullanacağı son etkinlik durumunu döner. */
export async function cancelEvent(eventId: string, signal?: AbortSignal): Promise<EventDetail> {
  return toDetail(await eventSend<unknown>(`${eventPath(eventId)}/cancel`, "POST", undefined, signal));
}

/** Oturum sahibinin katılımını kaydeder. Güncel kontenjan ayrıca etkinlikten okunur. */
export async function joinEvent(eventId: string, signal?: AbortSignal): Promise<void> {
  await eventSend<unknown>(`${eventPath(eventId)}/participations`, "POST", undefined, signal);
}

/** Yalnız oturum sahibinin katılımını silme isteğiyle iptal eder. */
export async function leaveEvent(eventId: string, signal?: AbortSignal): Promise<void> {
  await eventSend<unknown>(`${eventPath(eventId)}/participations/me`, "DELETE", undefined, signal);
}

/** Yetkili izleyici için katılım sayfasını okur. Profil kartları ayrıca toplu yüklenir. */
export async function fetchParticipants(eventId: string, page: number, signal?: AbortSignal): Promise<ParticipantPage> {
  const raw = record(await eventGet<unknown>(`${eventPath(eventId)}/participants?page=${page}&size=${PARTICIPANT_PAGE_SIZE}`, signal));
  return {
    items: list(raw.items).flatMap((item) => {
      const participant = record(item);
      const joinedAt = text(participant.joinedAt);
      return isUuid(participant.userId) && joinedAt ? [{ userId: participant.userId, joinedAt }] : [];
    }),
    page: count(raw.page),
    totalItems: count(raw.totalItems),
    hasNext: raw.hasNext === true
  };
}

/** EVT-23: yalnız kendi kayıtları. `status` kayıt durumudur, doğrulanmış fiilî katılım değildir. */
export async function fetchMyParticipations(state: HistoryState, page: number, signal?: AbortSignal): Promise<MyParticipationPage> {
  const raw = record(await eventGet<unknown>(`/api/v1/event/me/participations?eventState=${state}&page=${page}&size=${HISTORY_PAGE_SIZE}`, signal));
  return {
    items: list(raw.items).flatMap((item): MyParticipation[] => {
      const entry = record(item);
      const status = oneOf(entry.status, PARTICIPATION_STATUSES);
      const joinedAt = text(entry.joinedAt);
      const event = toSummary(entry.event);
      if (!isUuid(entry.participationId) || !status || !joinedAt || !event) return [];
      return [{ participationId: entry.participationId, status, joinedAt, cancelledAt: text(entry.cancelledAt), event }];
    }),
    page: count(raw.page),
    totalItems: count(raw.totalItems),
    hasNext: raw.hasNext === true
  };
}

/* ------------------------------ Oylama (EVT-20) ------------------------------ */

export async function fetchPoll(eventId: string, signal?: AbortSignal): Promise<EventPoll> {
  return toPoll(await eventGet<unknown>(`${eventPath(eventId)}/poll`, signal));
}

/** Soru ve sıralı seçenekleri etkinliğin oylaması olarak gönderir. */
export async function savePoll(eventId: string, question: string, options: readonly string[], signal?: AbortSignal): Promise<EventPoll> {
  return toPoll(await eventSend<unknown>(`${eventPath(eventId)}/poll`, "PUT", { question, options }, signal));
}

/** Seçilen seçenek kimliğini gönderir ve güncel tercihi sunucu yanıtından okur. */
export async function votePoll(eventId: string, optionId: string, signal?: AbortSignal): Promise<EventPoll> {
  return toPoll(await eventSend<unknown>(`${eventPath(eventId)}/poll/vote`, "PUT", { optionId }, signal));
}

/* ------------------------------ Diğer servisler ------------------------------ */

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
 * Kullanıcı kartları: User Service toplu ucu (`POST /api/v1/user/profiles/batch`; çerez varsa CSRF ister). Benzersiz kimlikler
 * tek istekte gider (en çok 50); silinmiş hesap kimliği gönderilmez. Yanıtta olmayan kullanıcı "bilinmeyen" gösterilir.
 */
export async function fetchUserCards(userIds: readonly string[], signal?: AbortSignal): Promise<UserCard[]> {
  const ids = [...new Set(userIds)].filter((id) => isUuid(id) && id !== DELETED_ACCOUNT_ID).slice(0, DIRECTORY_BATCH_SIZE);
  if (ids.length === 0) return [];
  const response = record(await eventSend<unknown>("/api/v1/user/profiles/batch", "POST", { userIds: ids }, signal));
  return list(response.items).flatMap((item) => {
    const raw = record(item);
    if (!isUuid(raw.userId)) return [];
    return [{ userId: raw.userId, username: text(raw.username), displayName: text(raw.displayName), avatarUrl: safeAvatarUrl(record(raw.avatar).small ?? record(raw.avatar).large) }];
  });
}

/** Toplu sorgu ile arama sonuçlarını aynı oyun kartına çevirir. Eksik kayıtları eler. */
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

/** Oyun kartları: Game Service toplu ucu (anonim; çerez gönderilirse Gateway CSRF ister, bu yüzden `omit`). */
export async function fetchGameCards(gameIds: readonly string[], signal?: AbortSignal): Promise<GameCard[]> {
  const ids = [...new Set(gameIds)].filter(isUuid).slice(0, DIRECTORY_BATCH_SIZE);
  if (ids.length === 0) return [];
  const response = record(
    await apiRequest<unknown>("/api/v1/game/games/batch", {
      method: "POST",
      signal,
      cache: "no-store",
      credentials: "omit",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ gameIds: ids })
    })
  );
  return list(response.items).flatMap(toGameCard);
}

/** Oyun seçici araması (Game yerel katalog, anonim). */
export async function searchGames(q: string, signal?: AbortSignal): Promise<GameCard[]> {
  const query = new URLSearchParams({ q: q.trim(), size: String(GAME_SEARCH_SIZE) });
  const response = record(
    await apiRequest<unknown>(`/api/v1/game/games/search?${query}`, { signal, cache: "no-store", headers: { Accept: "application/json" } })
  );
  return list(response.items).flatMap((item) => toGameCard(record(item).game));
}
