/**
 * Content Service sözleşmesi (docs/api.md → CONTENT; kaynak: content-service DTO'ları). Alan adları backend ile birebir
 * aynıdır; yanıtlar `content-api.ts` içinde güvenle ayrıştırılır, bilinmeyen değerler arayüze taşınmaz.
 */
export type ContentType = "NEWS" | "ANNOUNCEMENT" | "USER_CONTENT";
export type ContentStatus = "DRAFT" | "PUBLISHED" | "REMOVED" | "ARCHIVED";
export type CampaignStatus = "UPCOMING" | "ACTIVE" | "EXPIRED";
export type ContentLocale = "tr" | "en";
export type CategoryKind = "PLATFORM" | "TOPIC";

export const CONTENT_TYPES: readonly ContentType[] = ["NEWS", "ANNOUNCEMENT", "USER_CONTENT"];
export const CONTENT_LOCALES: readonly ContentLocale[] = ["tr", "en"];
/** Hesabı kalıcı silinmiş yazar/karar veren kimliği: User Service'e gönderilmez, "Silinmiş hesap" gösterilir. */
export const DELETED_ACCOUNT_ID = "00000000-0000-0000-0000-000000000000";
/** Kampanya kategorisi kampanya ucundan yönetilir; kategori seçicide gösterilmez ama 5 kategori sınırına sayılır. */
export const CAMPAIGN_CATEGORY = "CAMPAIGN";

export type Category = { code: string; kind: CategoryKind; nameTr: string; nameEn: string };

export type Campaign = { startsAt: string | null; endsAt: string; status: CampaignStatus };

export type ContentImage = {
  id: string;
  contentId: string;
  width: number;
  height: number;
  sortOrder: number;
  /** Gateway'e göreli yol `contentUrl`'den üretilmiş tam adres. */
  src: string;
  altTr: string | null;
  altEn: string | null;
};

export type ContentSource = { title: string; url: string; date: string | null };

/** Akış kartı (`GET /contents`): gövde taşımaz; kapak ilk görseldir. */
export type ContentCard = {
  id: string;
  authorId: string;
  type: ContentType;
  locale: ContentLocale;
  title: string;
  summary: string | null;
  gameId: string | null;
  categories: string[];
  coverSrc: string | null;
  coverAlt: string | null;
  featured: boolean;
  publishedAt: string | null;
  eventId: string | null;
  campaign: Campaign | null;
};

/** Yönetim listesi kartı (`GET /me/contents`): her durumda; kaldırma gerekçesi yazarına görünür. */
export type ManagedCard = ContentCard & {
  status: ContentStatus;
  createdAt: string;
  updatedAt: string;
  removedAt: string | null;
  removalReason: string | null;
};

/** İçerik detayı (`GET /contents/{id}`): metin `locale` dilindedir; `availableLocales[0]` içeriğin ana dilidir. */
export type ContentDetail = {
  id: string;
  authorId: string;
  type: ContentType;
  status: ContentStatus;
  locale: ContentLocale;
  title: string;
  summary: string | null;
  body: string | null;
  images: ContentImage[];
  createdAt: string;
  updatedAt: string;
  gameId: string | null;
  categories: string[];
  sources: ContentSource[];
  featured: boolean;
  publishedAt: string | null;
  availableLocales: ContentLocale[];
  removedAt: string | null;
  removalReason: string | null;
  eventId: string | null;
  campaign: Campaign | null;
};

export type Page<T> = { items: T[]; nextCursor: string | null };

export type ModerationAction = {
  id: string;
  action: "REMOVE" | "RESTORE";
  resultingStatus: ContentStatus;
  actorId: string | null;
  actorRole: "MODERATOR" | "ADMIN" | null;
  reason: string | null;
  createdAt: string;
};

/** User Service toplu kartından yalnız ad ve avatar. */
export type AuthorCard = { userId: string; username: string | null; displayName: string | null; avatarUrl: string | null };

/** Game Service toplu kartından yalnız ad ve kapak. */
export type GameCard = { gameId: string; title: string; coverUrl: string | null };

/** Event Service etkinlik özetinden duyuru için gereken alanlar (liste ya da detay). */
export type EventSummary = {
  id: string;
  title: string;
  startsAt: string;
  endsAt: string;
  status: "PLANNED" | "ACTIVE" | "COMPLETED" | "CANCELLED";
};

/** Herkese açık akış filtreleri (URL query'sinde taşınır). */
export type FeedFilters = {
  q: string;
  type: ContentType | "";
  category: string;
  gameId: string;
  period: DatePeriod;
  eventId: string;
  campaignStatus: CampaignStatus | "";
};

export type DatePeriod = "" | "day" | "week" | "month" | "year";

/** Bir dildeki düzenlenebilir metin. */
export type LocaleText = { title: string; summary: string; body: string };
