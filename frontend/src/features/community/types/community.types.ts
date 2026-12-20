/** Community API tipleri (kaynak: docs/api.md → COMMUNITY). Gövde düz metindir; HTML olarak yorumlanmaz. */

/** Gönderi kategorileri (akış süzgeci ve gönderi formu). */
export const postCategories = ["GENERAL", "GUIDE", "QUESTION", "SCREENSHOT"] as const;
export type PostCategory = (typeof postCategories)[number];

/** Oyuna bağlı içerik türleri: rehber, paskalya yumurtası, deneyim. Başlık ve (yumurtada) kaynak bağlantısı yalnız bu türlerde olur. */
export const gameContentTypes = ["GUIDES", "EASTER_EGGS", "EXPERIENCES"] as const;
export type GameContentType = (typeof gameContentTypes)[number];

/**
 * Sunucunun sıralayabildiği ölçütler. Zaman yönleri NEWEST/OLDEST; sayaç ölçütleri azalan: POPULAR (beğeni + yorum),
 * MOST_LIKED (yukarı oy), MOST_REPOSTED (görünür yeniden paylaşım).
 */
export const postSorts = ["NEWEST", "POPULAR", "OLDEST", "MOST_LIKED", "MOST_REPOSTED"] as const;
export type PostSort = (typeof postSorts)[number];

/** Rapor gerekçeleri; çeviri anahtarları `Community.report.reasons.<değer>` altındadır. */
export const reportReasons = [
  "SPAM",
  "HARASSMENT",
  "HATE_SPEECH",
  "SEXUAL_CONTENT",
  "VIOLENCE",
  "ILLEGAL_CONTENT",
  "MISINFORMATION",
  "OTHER"
] as const;
export type ReportReason = (typeof reportReasons)[number];

/** Gönderiye bağlı sunucu görseli (`contentUrl` yerine `imageSrc` ile gateway adresi kurulur). */
export type PostImage = {
  id: string;
  postId: string;
  mimeType: "image/jpeg" | "image/png";
  sizeBytes: number;
  width: number;
  height: number;
  sortOrder: number;
  contentUrl: string;
  createdAt: string;
};

/** Repost'un orijinali. `available=false` ise yalnız `postId` vardır (silinmiş, gizli ya da engelli). */
export type RepostSource = {
  postId: string;
  available: boolean;
  spoiler?: boolean;
  authorId?: string | null;
  gameId?: string | null;
  category?: PostCategory;
  body?: string | null;
  createdAt?: string;
  images?: PostImage[];
};

/** Akış, detay ve liste ekranlarının kullandığı gönderi görünümü (sayaçlar ve görüntüleyene özel alanlarla). */
export type PostView = {
  id: string;
  authorId: string;
  gameId: string | null;
  forumId: string | null;
  category: PostCategory;
  body: string | null;
  status: "VISIBLE" | "HIDDEN" | "DELETED";
  createdAt: string;
  updatedAt: string;
  /** Yukarı oy sayısı (eski "beğeni" sayacı). */
  likeCount: number;
  commentCount: number;
  likedByMe: boolean;
  images: PostImage[];
  repostOf: RepostSource | null;
  contentType: GameContentType | null;
  title: string | null;
  /** Yalnız forum konusunda: en yeni görünür yanıtın ya da açılışın zamanı. Diğer gönderilerde ve eski sunucuda null/yok. */
  lastActivityAt?: string | null;
  /** Yalnız forum konusunda: konunun forumu (ad ve forum sayfası bağlantısı). Eski sunucuda yoktur; `forumId` yine doludur. */
  forum?: ForumSummary | null;
  /** Aşağı oy sayısı. Eski sunucu sürümü bu alanı göndermeyebilir (yoksa 0 sayılır). */
  downvoteCount?: number;
  /** Görüntüleyenin oyu; misafir ya da oy yoksa null. Eski sunucu sürümünde yoktur (`likedByMe`den türetilir). */
  myVote?: PostVote | null;
};

/** Gönderi oyunun yönü. */
export type PostVote = "UP" | "DOWN";

/** Oluşturma/düzenleme yanıtı (sayaçsız `PostResponse`). */
export type PostRecord = Omit<PostView, "likeCount" | "commentCount" | "likedByMe" | "images" | "repostOf" | "downvoteCount" | "myVote" | "lastActivityAt" | "forum">;

/** Gönderi listesi sayfası; `nextCursor` null ise liste biter. */
export type PostPage = { items: PostView[]; nextCursor: string | null };

/** Beğeni (`/like`) uç noktasının yanıtı; arayüz artık oy uç noktalarını (`VoteState`) kullanır. */
export type LikeState = { postId: string; liked: boolean; likeCount: number };

/** Oy verme/kaldırma yanıtı: güncel sayaçlar ve görüntüleyenin oyu. */
export type VoteState = { postId: string; myVote: PostVote | null; likeCount: number; downvoteCount: number };

/** Yorum ya da yanıt (`parentCommentId` doluysa yanıt). Silinmiş yorumun `body` ve `authorId` alanları boştur. */
export type CommentView = {
  id: string;
  postId: string;
  authorId: string | null;
  parentCommentId: string | null;
  body: string | null;
  status: "VISIBLE" | "DELETED";
  createdAt: string;
  updatedAt: string;
  replyCount: number;
};

/** Yorum listesi sayfası (imleçli). */
export type CommentPage = { items: CommentView[]; nextCursor: string | null };

/** Oyun forumu. `HIDDEN` forum yalnız moderasyon ekranında görünür. */
export type Forum = {
  id: string;
  gameId: string | null;
  slug: string;
  title: string;
  description: string | null;
  status: "VISIBLE" | "HIDDEN";
  createdAt: string;
  updatedAt: string;
  /** Forumu takip eden hesap sayısı (eski sunucuda yoktur). */
  followerCount?: number;
  /** Görüntüleyen forumu takip ediyor mu (misafirde her zaman false; eski sunucuda yoktur). */
  followedByMe?: boolean;
};

/** Gönderi kartındaki forum özeti. */
type ForumSummary = { id: string; slug: string; title: string; gameId: string | null };

/** Takip/takibi bırakma yanıtı. */
export type ForumFollowState = { forumId: string; following: boolean; followerCount: number };

/** Akış kapsamı: tümü (genel + tüm görünür forumlar) ya da yalnız takip edilen forumlar (oturum gerekir). */
export type FeedScope = "ALL" | "FOLLOWING";

/** Forum listesi sayfası (imleçli). */
export type ForumPage = { items: Forum[]; nextCursor: string | null };

/** Yazar için görünen bilgi (User Service toplu profilinden); alanlar yoksa `null` ve arayüz yedek etiket gösterir. */
export type AuthorCard = {
  userId: string;
  username: string | null;
  displayName: string | null;
  avatarUrl: string | null;
};

/** Oyun için görünen bilgi (Game Service toplu kartından): başlık ve https kapak adresi. */
export type GameCard = { gameId: string; title: string; coverUrl: string | null };

/** Silinmiş hesabın yer tutucu kimliği (Community hesap silmede içeriği bu kimliğe taşır). */
export const DELETED_ACCOUNT_ID = "00000000-0000-0000-0000-000000000000";

/** Akış, Gönderilerim ve forum konuları listelerinin süzgeçleri. Boş metin/boş seçim "süzgeç yok" demektir. */
export type PostFilters = {
  q: string;
  gameId: string;
  category: PostCategory | "";
  /** Yerel tarih (`YYYY-MM-DD`); boş = sınır yok. */
  fromDate: string;
  toDate: string;
  /** Ana sıralama ölçütü. */
  sort: PostSort;
  /** Eşitlikte sırayla uygulanan ikincil ölçütler (öncelik sırasıyla); yoksa tek ölçüt. */
  thenBy?: PostSort[];
};

/** Sıralama ölçütleri öncelik sırasıyla (ana ölçüt + ikinciller). */
export function sortKeys(filters: Pick<PostFilters, "sort" | "thenBy">): PostSort[] {
  return [filters.sort, ...(filters.thenBy ?? [])];
}

/** Ölçüt listesini süzgeçlere yazar; boş liste varsayılana (En yeni) döner. */
export function withSortKeys(filters: PostFilters, keys: readonly PostSort[]): PostFilters {
  const [first = "NEWEST", ...rest] = keys;
  const base: PostFilters = { ...filters };
  delete base.thenBy;
  return rest.length > 0 ? { ...base, sort: first, thenBy: [...rest] } : { ...base, sort: first };
}

/** Sıralama dışındaki süzgeçlerden biri etkin mi? (Sıralama süzgeç sayılmaz.) */
export function hasActiveFilters(filters: PostFilters): boolean {
  return Boolean(filters.q || filters.gameId || filters.category || filters.fromDate || filters.toDate);
}

/** Süzgeçsiz varsayılan durum: En yeni sıralaması. */
export const emptyFilters: PostFilters = {
  q: "",
  gameId: "",
  category: "",
  fromDate: "",
  toDate: "",
  sort: "NEWEST"
};
