/**
 * Profil sekmelerinin diğer servislerden okuduğu veriler. Hepsi arayüzün ihtiyacı kadar daraltılmış, savunmacı okunmuş
 * biçimlerdir (bilinmeyen alanlar yok sayılır); sayı bilinmiyorsa uydurulmaz, ilgili alan `null` olur.
 */

/** `GET /api/v1/library/entries/statistics`: kendi koleksiyonun sayıları. */
export type LibraryStats = { total: number; favorite: number; completed: number };

/** `GET /api/v1/social/friends` bir satırı. Ad ve avatar User'dadır, burada yalnız kimlik gelir. */
export type FriendEntry = { friendId: string; since: string | null };
/** `hasMore`: sunucu bu sayfadan sonra da arkadaş olduğunu söylüyor (toplam sayı verilmez). */
export type FriendsPage = { items: FriendEntry[]; hasMore: boolean };

/** `POST /api/v1/user/profiles/batch` kartı. */
export type PlayerCard = { userId: string; username: string | null; displayName: string | null; avatar: string | null };

/** `GET /api/v1/community/users/{userId}/posts` öğesinin profilde gösterilen kısmı. */
export type RecentPost = {
  id: string;
  title: string | null;
  body: string | null;
  createdAt: string | null;
  likeCount: number;
  commentCount: number;
  isRepost: boolean;
  /** Yalnız sahibi görür: moderasyonla gizlenmiş gönderi. */
  hidden: boolean;
};

/** Aktivite sekmesinin bir listesi: son kayıtlar ve sunucu söylüyorsa toplam sayı (söylemiyorsa `null`, uydurulmaz). */
export type ActivityPage<T> = { items: T[]; total: number | null };

/** `GET /api/v1/content/me/contents` öğesi: kendi haber ve içeriklerin (taslak ve kaldırılanlar dahil). */
export type MyNews = {
  id: string;
  title: string | null;
  summary: string | null;
  status: "DRAFT" | "PUBLISHED" | "REMOVED" | "ARCHIVED";
  createdAt: string | null;
};

/** `GET /api/v1/review/reviews/mine` öğesi. Oyun adı Review'dan gelmez. `version` silme isteği için gerekir. */
export type MyReview = {
  id: string;
  gameId: string;
  body: string | null;
  status: "VISIBLE" | "HIDDEN" | "ARCHIVED";
  version: number;
  createdAt: string | null;
};

/** `GET /api/v1/hardware/reviews/mine` öğesi. Ürün adı Hardware yanıtında yoktur. */
export type MyHardwareReview = {
  id: string;
  productId: string;
  body: string | null;
  rating: number | null;
  hidden: boolean;
  createdAt: string | null;
};

/** `GET /api/v1/lfp/listings/mine` öğesi. */
export type MyListing = {
  id: string;
  gameTitle: string | null;
  description: string | null;
  status: "OPEN" | "CLOSED" | "EXPIRED";
  createdAt: string | null;
};

/** `GET /api/v1/event/me/participations` öğesi. `cancelled`: kayıt ya da etkinlik iptal edilmiş. */
export type MyParticipation = {
  id: string;
  eventId: string;
  title: string | null;
  startsAt: string | null;
  cancelled: boolean;
};

/** Bilgisayar türü (Hardware servisi kodları). */
export type ComputerType = "DESKTOP" | "LAPTOP" | "OTHER";

/** `GET /api/v1/hardware/profiles/statistics`. Kapasite yalnız kayıtlı değerlerin toplamıdır; eksikler ayrı sayılır. */
export type HardwareSummary = {
  computers: number;
  byType: Partial<Record<ComputerType, number>>;
  componentUnits: number;
  ramGb: number;
  ramUnitsWithoutCapacity: number;
  storageGb: number;
  storageUnitsWithoutCapacity: number;
};

/** Bir performans ölçümünün özeti: oturum sayısı ve ortalama/en düşük/en yüksek değer (yoksa `null`). */
export type PerformanceMetric = {
  metric: string;
  unit: string | null;
  sessions: number;
  average: number | null;
  min: number | null;
  max: number | null;
};

/** `GET /api/v1/performance/stats`: yalnız kendi oturumlarının özeti. */
export type PerformanceSummary = { sessions: number; samples: number; metrics: PerformanceMetric[] };
