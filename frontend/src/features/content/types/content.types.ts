/**
 * Content Service sözleşmesi (docs/api.md → CONTENT; kaynak: content-service DTO'ları). Alan adları backend ile birebir
 * aynıdır; yanıtlar `content-api.ts` içinde güvenle ayrıştırılır, bilinmeyen değerler arayüze taşınmaz.
 */
/** İçerik türü: kullanıcı haberi, yalnız yöneticinin yayımladığı resmî duyuru ve kullanıcı içeriği. */
export type ContentType = "NEWS" | "ANNOUNCEMENT" | "USER_CONTENT";
/** Yaşam döngüsü: yalnız `PUBLISHED` herkese açıktır; taslak ve kaldırılmış içerik yalnız yetkilisine görünür. */
export type ContentStatus = "DRAFT" | "PUBLISHED" | "REMOVED" | "ARCHIVED";
/** Kampanya penceresinin yanıt anındaki durumu (sunucu hesaplar; arayüz saatten türetmez). */
type CampaignStatus = "UPCOMING" | "ACTIVE" | "EXPIRED";
export type ContentLocale = "tr" | "en";
/** Kategori grubu: kategori seçicide ve filtre çubuğunda gruplar bu sırayla listelenir. */
type CategoryKind = "PLATFORM" | "TOPIC" | "GENRE";
export const CATEGORY_KINDS: readonly CategoryKind[] = ["PLATFORM", "TOPIC", "GENRE"];
export type VoteDirection = "UP" | "DOWN";

/** Sunucudan gelen `type` ve `locale` değerlerini doğrulamak için izin verilen kümeler (bilinmeyen değer ayrıştırmada elenir). */
export const CONTENT_TYPES: readonly ContentType[] = ["NEWS", "ANNOUNCEMENT", "USER_CONTENT"];
export const CONTENT_LOCALES: readonly ContentLocale[] = ["tr", "en"];
/** Hesabı kalıcı silinmiş yazar/karar veren kimliği: User Service'e gönderilmez, "Silinmiş hesap" gösterilir. */
export const DELETED_ACCOUNT_ID = "00000000-0000-0000-0000-000000000000";
/** Kampanya kategorisi kampanya ucundan yönetilir; kategori seçicide gösterilmez ama 5 kategori sınırına sayılır. */
export const CAMPAIGN_CATEGORY = "CAMPAIGN";

/** Sabit kategori kataloğu girdisi (`GET /categories`): kod sunucudan, adlar iki dilde gelir. */
export type Category = { code: string; kind: CategoryKind; nameTr: string; nameEn: string };

/** Duyuru kampanyası: başlangıç isteğe bağlıdır, bitiş zorunludur (ISO-8601 anı). */
export type Campaign = { startsAt: string | null; endsAt: string; status: CampaignStatus };

/** Sunucudaki içerik görseli; `src`, yalnız content-service'in kendi görsel yolundan üretilmiş adrestir (bkz. `imageSrc`). */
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

/**
 * Kaynak bağlantısı (V201) ve kaynak adı (V202) ayrı ayrı isteğe bağlıdır; en az biri doludur. Yayın tarihi kaynak başına değil
 * haber başınadır (`ContentDetail.sourcePublicationDate`, V202); `date` eski kayıtların alanıdır ve okunabilir kalır.
 */
export type ContentSource = { title: string | null; url: string | null; date: string | null };

/**
 * Oylar ve yorum sayısı (V200). `myVote` yalnız oturumlu kullanıcıya dolu gelir; skor = yukarı − aşağı. Sayaçlar sunucunun
 * atomik sayaçlarıdır; arayüz iyimser güncelleme yapmaz.
 */
export type Interaction = { upvoteCount: number; downvoteCount: number; score: number; commentCount: number; myVote: VoteDirection | null };
export const NO_INTERACTION: Interaction = { upvoteCount: 0, downvoteCount: 0, score: 0, commentCount: 0, myVote: null };

/** Oy ucunun yanıtı (`PUT/DELETE /contents/{id}/vote`). */
export type VoteState = { contentId: string; myVote: VoteDirection | null; upvoteCount: number; downvoteCount: number; score: number };

/** Haber yorumu (tek seviye yanıt). Silinmiş/kaldırılmış yorumda metin ve yazar gelmez (yanıtları varsa yer tutucu kalır). */
export type NewsComment = {
  id: string;
  contentId: string;
  parentId: string | null;
  authorId: string | null;
  body: string | null;
  status: "VISIBLE" | "DELETED" | "REMOVED";
  createdAt: string;
};

/** Yorum listesinin bir sayfası: imleç opaktır; `commentCount` içeriğin toplam görünür yorum sayısıdır. */
export type CommentPage = { items: NewsComment[]; nextCursor: string | null; commentCount: number };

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
  interaction: Interaction;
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
  sourcePublicationDate: string | null;
  featured: boolean;
  publishedAt: string | null;
  availableLocales: ContentLocale[];
  removedAt: string | null;
  removalReason: string | null;
  eventId: string | null;
  campaign: Campaign | null;
  interaction: Interaction;
};

/** İmleçli (keyset) sayfa: `nextCursor` boşsa liste biter. */
export type Page<T> = { items: T[]; nextCursor: string | null };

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

/**
 * Topluluk → Haberler akış filtreleri (URL query'sinde taşınır). Tek arama kutusu (`q`) haber metninde ve oyun adında arar;
 * kategoriler çoklu seçilir (herhangi biri eşleşir), dönem "Tüm Zamanlar" ya da son gün/hafta/ay/yıl. `gameId` ve `eventId`
 * yalnız detaydaki bağlantılardan gelir (oyunun haberleri, etkinliğin duyuruları) ve kaldırılabilir filtre olarak görünür.
 */
export type FeedFilters = {
  q: string;
  categories: string[];
  gameId: string;
  period: DatePeriod;
  eventId: string;
};

/** Akış dönemi süzgeci: boş değer "Tüm Zamanlar"dır, diğerleri şimdiden geriye son gün/hafta/ay/yıldır. */
export type DatePeriod = "" | "day" | "week" | "month" | "year";

/** Bir dildeki düzenlenebilir metin. */
export type LocaleText = { title: string; summary: string; body: string };

/** Kimlik çözümleme sonucu: `loading` (henüz bilinmiyor), `missing` (yanıtta yok ya da okunamadı), `deleted` (silinmiş hesap). */
export type Lookup<T> = { state: "loading" } | { state: "missing" } | { state: "deleted" } | { state: "found"; value: T };

/**
 * Ekrandaki kartların ortak bağlamı: yazar ve oyun kartları sayfa başına toplu okunur (kart başına istek yok), kategori adı
 * arayüz dilindedir. Kartın kendisi (`news-post-card.tsx`) ad aramak için istek atmaz, adları bu bağlamdan okur.
 */
export type CardContext = {
  author: (id: string) => Lookup<AuthorCard>;
  game: (id: string | null) => Lookup<GameCard>;
  categoryName: (code: string) => string | null;
};
