/**
 * Event Service sözleşmesinin istemci tipleri (docs/api.md → EVENT, evt-arayuz-sozlesmesi.md). Tüm uçlar oturum ister.
 * `status` saklanan değerdir ve zamanla ilerlemez; "sürüyor/bitti" ayrımı istemcide zamanlardan hesaplanır (`event-time.ts`).
 */
export const EVENT_TYPES = ["TOURNAMENT", "GAME_NIGHT", "COMMUNITY", "POLL", "OTHER"] as const;
export type EventType = (typeof EVENT_TYPES)[number];

export const EVENT_PLATFORMS = ["PC", "PLAYSTATION", "XBOX", "NINTENDO_SWITCH", "MOBILE", "VR"] as const;
export type EventPlatform = (typeof EVENT_PLATFORMS)[number];

export const EVENT_STATUSES = ["PLANNED", "ACTIVE", "COMPLETED", "CANCELLED"] as const;
export type EventStatus = (typeof EVENT_STATUSES)[number];

export const PARTICIPATION_STATUSES = ["ACTIVE", "CANCELLED_BY_USER", "CANCELLED_BY_EVENT", "ATTENDED"] as const;
export type ParticipationStatus = (typeof PARTICIPATION_STATUSES)[number];

/** Liste ve takvim öğesi (açıklama taşımaz). */
export type EventSummary = {
  id: string;
  /** Silinmiş düzenleyicide `null`. */
  organizerId: string | null;
  type: EventType;
  gameId: string | null;
  platforms: EventPlatform[];
  title: string;
  startsAt: string;
  endsAt: string;
  status: EventStatus;
  /** `null` sınırsızdır. */
  capacity: number | null;
  participantCount: number;
  remainingCapacity: number | null;
  /** İzleyicinin geçerli kaydı (`ACTIVE` ya da `ATTENDED`); yoksa `null`. */
  viewerParticipation: ParticipationStatus | null;
  /** Katıl düğmesinin tek kaynağı. */
  joinable: boolean;
};

export type EventDetail = EventSummary & { description: string; createdAt: string; updatedAt: string };

export type EventPage = { items: EventSummary[]; page: number; size: number; totalItems: number; totalPages: number; hasNext: boolean };

export type EventCalendar = { from: string; to: string; items: EventSummary[] };

export type Participant = { userId: string; joinedAt: string };
export type ParticipantPage = { items: Participant[]; page: number; totalItems: number; hasNext: boolean };

export type HistoryState = "ALL" | "UPCOMING" | "COMPLETED" | "CANCELLED";
export type MyParticipation = { participationId: string; status: ParticipationStatus; joinedAt: string; cancelledAt: string | null; event: EventSummary };
export type MyParticipationPage = { items: MyParticipation[]; page: number; totalItems: number; hasNext: boolean };

type PollOption = { id: string; label: string };
type PollResults = { totalVotes: number; options: Array<{ optionId: string; votes: number }> };
export type EventPoll = {
  eventId: string;
  question: string;
  options: PollOption[];
  myVoteOptionId: string | null;
  votingOpen: boolean;
  /** Yalnız etkinlik bitince dolar; `null` iken sayı ya da yüzde gösterilmez. */
  results: PollResults | null;
};

/** Liste/takvim filtreleri (URL'de taşınır). */
export type EventFilters = {
  q: string;
  types: EventType[];
  platforms: EventPlatform[];
  gameId: string;
  /** Yerel `yyyy-mm-dd` (kullanıcının günü); istekte UTC'ye çevrilir. */
  from: string;
  to: string;
};

/** Oluşturma ve tam yerine koyan güncelleme gövdesi. `type` yalnız oluşturmada gönderilir. */
export type EventWriteBody = {
  type?: EventType;
  title: string;
  description: string;
  startsAt: string;
  endsAt: string;
  gameId?: string;
  platforms?: EventPlatform[];
  capacity?: number;
};

export type UserCard = { userId: string; username: string | null; displayName: string | null; avatarUrl: string | null };
export type GameCard = { gameId: string; title: string; coverUrl: string | null };

export const DELETED_ACCOUNT_ID = "00000000-0000-0000-0000-000000000000";

/** Arama alanı, URL ve API için ortak karakter sınırı. */
export const SEARCH_MAX = 100;

/** Kullanıcı ve oyun kartlarını toplu okurken istek başına kimlik sınırı. */
export const DIRECTORY_BATCH_SIZE = 50;
