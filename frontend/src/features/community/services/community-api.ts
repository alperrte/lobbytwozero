/**
 * Community istemcisi: tüm çağrılar `communityGet` / `communitySend` (çerez + CSRF) üzerinden Gateway'e gider;
 * kancalar (`hooks/`) bu fonksiyonları çağırır. Yetki (giriş, sahiplik, MODERATOR/ADMIN) sunucuda denetlenir,
 * burada yalnız istek kurulur ve yanıt türlenir.
 */

import { apiRequest, apiUrl } from "@/shared/lib/api/client";
import {
  DELETED_ACCOUNT_ID,
  type AuthorCard,
  type CommentPage,
  type CommentView,
  type Forum,
  type ForumFollowState,
  type ForumPage,
  type GameCard,
  type GameContentType,
  type PostCategory,
  type PostImage,
  type PostPage,
  type PostRecord,
  type PostView,
  type PostVote,
  type ReportReason,
  type VoteState
} from "../types/community.types";
import { communityGet, communitySend, communityUpload } from "./community-http";
import { invalidateListSnapshots } from "./list-snapshot";
import { invalidateMyPosts } from "./my-posts-snapshot";
import { MAX_QUERY, PAGE_SIZE } from "./post-query";

/** Forum listesi aramasında gönderilen en çok oyun kimliği sayısı. */
const MAX_FORUM_GAME_IDS = 20;
/** User ve Game toplu uçlarına tek istekte gönderilen en çok kimlik sayısı. */
const MAX_BATCH_IDS = 50;
/** Oyun seçici aramasının getirdiği en çok sonuç (`size` sorgu parametresi, metin olarak gider). */
const GAME_SEARCH_SIZE = "8";

/** Veri değiştiren isteğin başarısında "Gönderilerim" anlık görüntüsü geçersiz kılınır (bayat liste gösterilmez). */
function changed<T>(request: Promise<T>): Promise<T> {
  return request.then((value) => {
    invalidateMyPosts();
    invalidateListSnapshots();
    return value;
  });
}

/** `limit` ve (varsa) `cursor` içeren sorgu dizgisi; imleçli sayfalamanın ortak parçası. */
function cursorQuery(limit: number, cursor?: string | null): string {
  const query = new URLSearchParams();
  query.set("limit", String(limit));
  if (cursor) query.set("cursor", cursor);
  return query.toString();
}

/** Rapor gövdesi: gerekçe her zaman, ayrıntı yalnız doluysa gönderilir. */
function reportBody(reason: ReportReason, detail: string) {
  return detail ? { reason, detail } : { reason };
}

/* ------------------------------- Gönderiler ------------------------------ */

const postsPath = "/api/v1/community/posts" as const;

/**
 * Gönderi sayfası (imleçli). `query` `buildPostQuery` çıktısıdır; `userId` verilirse o kullanıcının gönderileri
 * (`/users/{id}/posts`, oturum gerekir), verilmezse genel akış istenir.
 */
export const fetchPostPage = (query: string, signal?: AbortSignal, userId?: string) =>
  communityGet<PostPage>(userId ? `/api/v1/community/users/${userId}/posts?${query}` : `${postsPath}?${query}`, signal);

/** Tek gönderi (detay ekranı); görünürlük kararı sunucudadır (gizli/erişilemeyen gönderi 404). */
export const fetchPost = (postId: string, signal?: AbortSignal) => communityGet<PostView>(`${postsPath}/${postId}`, signal);

type CreatePostInput = {
  body: string;
  category?: PostCategory;
  gameId?: string;
  forumId?: string;
  contentType?: GameContentType;
  title?: string;
};

/** Gönderi ya da forum konusu oluşturur (`forumId` verilirse konu). Giriş gerekir; başarıda liste anlık görüntüleri geçersiz olur. */
export const createPost = (input: CreatePostInput) => changed(communitySend<PostRecord>(postsPath, "POST", input));

/** Gönderiyi düzenler (yalnız sahibi; sunucu denetler). */
export const updatePost = (postId: string, input: { body: string; category?: PostCategory; title?: string }) =>
  changed(communitySend<PostRecord>(`${postsPath}/${postId}`, "PATCH", input));

/** Gönderiyi siler (yalnız sahibi ya da moderatör; sunucu denetler). */
export const deletePost = (postId: string) => changed(communitySend<void>(`${postsPath}/${postId}`, "DELETE"));

/** Gönderiye oyun bağlar (ya da bağlı oyunu değiştirir). */
export const linkPostGame = (postId: string, gameId: string) =>
  changed(communitySend<PostRecord>(`${postsPath}/${postId}/game`, "PUT", { gameId }));
/** Gönderinin oyun bağlantısını kaldırır. */
export const unlinkPostGame = (postId: string) => changed(communitySend<void>(`${postsPath}/${postId}/game`, "DELETE"));

/** Yukarı/aşağı oy verir ya da yönünü değiştirir (aynı oyu tekrarlamak sunucuda etkisizdir). */
export const votePost = (postId: string, vote: PostVote) =>
  communitySend<VoteState>(`${postsPath}/${postId}/vote`, "PUT", { vote });
/** Çağıranın oyunu (yönü ne olursa olsun) kaldırır. */
export const clearPostVote = (postId: string) => communitySend<VoteState>(`${postsPath}/${postId}/vote`, "DELETE");

/** Gönderiyi yeniden paylaşır; `comment` boşsa gövdesiz gönderilir, doluysa alıntı notu olur. */
export const repostPost = (postId: string, comment: string) =>
  changed(communitySend<PostView>(`${postsPath}/${postId}/reposts`, "POST", comment ? { comment } : undefined));

/** Gönderiyi moderasyona raporlar; `detail` boşsa gönderilmez. */
export const reportPost = (postId: string, reason: ReportReason, detail: string) =>
  communitySend<unknown>(`${postsPath}/${postId}/reports`, "POST", reportBody(reason, detail));

/** Gönderiye görsel yükler (`multipart`, tek dosya); görseller ekrandaki sırayla tek tek yüklenir. */
export const uploadPostImage = (postId: string, file: File) => changed(communityUpload<PostImage>(`${postsPath}/${postId}/images`, file));
/** Gönderiden tek görseli siler. */
export const deletePostImage = (postId: string, imageId: string) =>
  changed(communitySend<void>(`${postsPath}/${postId}/images/${imageId}`, "DELETE"));

/** Görsel adresi gateway'e göredir; `<img src>` ile doğrudan yüklenir (herkese açık gönderiler için kimlik gerekmez). */
export function imageSrc(image: Pick<PostImage, "postId" | "id">): string {
  return apiUrl(`/api/v1/community/posts/${image.postId}/images/${image.id}`);
}

/* -------------------------------- Yorumlar ------------------------------- */

/** `limit` yalnız kart içi yorum bölmesi içindir (küçük sayfalar); varsayılan 20. */
export const fetchComments = (postId: string, cursor: string | null, signal?: AbortSignal, limit: number = PAGE_SIZE) =>
  communityGet<CommentPage>(`${postsPath}/${postId}/comments?${cursorQuery(limit, cursor)}`, signal);

/** Tek yorum (bildirimden derin bağlantı). Erişim kuralları yanıt listesiyle aynıdır; silinmiş yorum içeriksiz döner. */
export const fetchComment = (commentId: string, signal?: AbortSignal) =>
  communityGet<CommentView>(`/api/v1/community/comments/${commentId}`, signal);

/** Bir yorumun yanıtları (imleçli, sayfa boyutu `PAGE_SIZE`). */
export const fetchReplies = (commentId: string, cursor: string | null, signal?: AbortSignal) =>
  communityGet<CommentPage>(`/api/v1/community/comments/${commentId}/replies?${cursorQuery(PAGE_SIZE, cursor)}`, signal);

/** Yorum ekler; `parentCommentId` verilirse yanıttır. */
export const createComment = (postId: string, body: string, parentCommentId?: string) =>
  communitySend<CommentView>(`${postsPath}/${postId}/comments`, "POST", parentCommentId ? { body, parentCommentId } : { body });

/** Yorumu düzenler (yalnız sahibi). */
export const updateComment = (commentId: string, body: string) =>
  communitySend<CommentView>(`/api/v1/community/comments/${commentId}`, "PATCH", { body });

/** Yorumu siler (sahibi ya da moderatör). */
export const deleteComment = (commentId: string) => communitySend<void>(`/api/v1/community/comments/${commentId}`, "DELETE");

/** Yorumu moderasyona raporlar; `detail` boşsa gönderilmez. */
export const reportComment = (commentId: string, reason: ReportReason, detail: string) =>
  communitySend<unknown>(`/api/v1/community/comments/${commentId}/reports`, "POST", reportBody(reason, detail));

/* --------------------------------- Forumlar ------------------------------- */

type ForumListOptions = {
  cursor?: string | null;
  limit?: number;
  /** Forum başlığında arar. */
  q?: string;
  /** Oyun adıyla aramada Game kataloğundan çözülen oyunlar (en çok 20). `q` ile birlikte verilirse ikisinden birine uyan forumlar döner. */
  gameIds?: readonly string[];
  /** true = yalnız takip ettiklerim (oturum gerekir), false = takip etmediklerim. */
  followed?: boolean;
};

/** Forum listesi sorgusu: `q` kırpılıp en çok `MAX_QUERY` karakter alınır; oyun kimlikleri tekilleştirilir ve sınırlanır. */
export function forumListQuery(options: ForumListOptions = {}): string {
  const query = new URLSearchParams(cursorQuery(options.limit ?? PAGE_SIZE, options.cursor));
  const q = options.q?.trim();
  if (q) query.set("q", q.slice(0, MAX_QUERY));
  for (const gameId of [...new Set(options.gameIds ?? [])].slice(0, MAX_FORUM_GAME_IDS)) query.append("gameIds", gameId);
  if (options.followed !== undefined) query.set("followed", String(options.followed));
  return query.toString();
}

/** Forum sayfası (imleçli); süzgeçler `ForumListOptions` ile verilir. */
export const fetchForums = (options: ForumListOptions, signal?: AbortSignal) =>
  communityGet<ForumPage>(`/api/v1/community/forums?${forumListQuery(options)}`, signal);

/** Tek forum (forum konuları ekranının başlığı). */
export const fetchForum = (forumId: string, signal?: AbortSignal) => communityGet<Forum>(`/api/v1/community/forums/${forumId}`, signal);

/** Forum açar (moderatör). Adres kısaltması (slug) sunucuda başlıktan benzersiz üretilir; her oyunun tek forumu olabilir (409). */
export const createForum = (input: { title: string; gameId: string; description?: string }) =>
  communitySend<Forum>("/api/v1/community/forums", "POST", input);

/** Forumu takip eder / takibi bırakır (ikisi de idempotent). "Takip ettiklerim" akışının anlık görüntüsü geçersiz olur. */
export const followForum = (forumId: string) =>
  communitySend<ForumFollowState>(`/api/v1/community/forums/${forumId}/follow`, "PUT").then((state) => {
    invalidateListSnapshots();
    return state;
  });

/** Forum takibini bırakır; `followForum` ile aynı geçersiz kılma kuralı geçerlidir. */
export const unfollowForum = (forumId: string) =>
  communitySend<ForumFollowState>(`/api/v1/community/forums/${forumId}/follow`, "DELETE").then((state) => {
    invalidateListSnapshots();
    return state;
  });

/* ------------------------- Diğer servisler (yalnız okuma) ----------------- */

type RawProfile = {
  userId?: unknown;
  username?: unknown;
  displayName?: unknown;
  avatar?: { small?: unknown; large?: unknown } | null;
};

const MEDIA_PATH = /^\/api\/v1\/user\/media\/[0-9a-f]{32}(-s)?\.(jpg|png|gif)$/;

/** Avatar adresi yalnız Gateway'in kullanıcı medya yolu ya da https olabilir; başka biçim yok sayılır. */
export function safeAvatarUrl(value: unknown): string | null {
  if (typeof value !== "string" || value === "") return null;
  if (MEDIA_PATH.test(value)) return apiUrl(value as `/${string}`);
  try {
    const url = new URL(value);
    if (url.protocol === "https:") return url.toString();
    if (url.protocol === "http:" && ["localhost", "127.0.0.1"].includes(url.hostname) && MEDIA_PATH.test(url.pathname)) {
      return url.toString();
    }
  } catch {
    // göreli ya da bozuk adres: gösterilmez
  }
  return null;
}

/** User Service toplu profil kartı (oturum ister). Yok/engelli/yasaklı hesaplar yanıtta sessizce atlanır. */
export async function fetchAuthorCards(userIds: readonly string[], signal?: AbortSignal): Promise<AuthorCard[]> {
  const ids = [...new Set(userIds)].filter((id) => id !== DELETED_ACCOUNT_ID).slice(0, MAX_BATCH_IDS);
  if (ids.length === 0) return [];
  const response = await communitySend<{ items?: RawProfile[] }>("/api/v1/user/profiles/batch", "POST", { userIds: ids }, signal);
  return (response.items ?? []).flatMap((item) =>
    typeof item.userId === "string"
      ? [
          {
            userId: item.userId,
            username: typeof item.username === "string" ? item.username : null,
            displayName: typeof item.displayName === "string" ? item.displayName : null,
            avatarUrl: safeAvatarUrl(item.avatar?.small)
          }
        ]
      : []
  );
}

type RawGameCard = { gameId?: unknown; title?: unknown; coverUrl?: unknown };

/** Ham oyun kaydını karta çevirir; kimlik ya da başlık yoksa boş dizi (listeden düşer). Kapak yalnız https olabilir. */
function toGameCard(raw: RawGameCard | undefined): GameCard[] {
  if (!raw || typeof raw.gameId !== "string" || typeof raw.title !== "string") return [];
  let coverUrl: string | null = null;
  if (typeof raw.coverUrl === "string") {
    try {
      coverUrl = new URL(raw.coverUrl).protocol === "https:" ? raw.coverUrl : null;
    } catch {
      coverUrl = null;
    }
  }
  return [{ gameId: raw.gameId, title: raw.title, coverUrl }];
}

/**
 * Game Service toplu kart (anonim). Bulunamayan oyunlar `unavailable` olur ve listeden düşer.
 * Çerezsiz gönderilir: Gateway çerezli POST'ta CSRF ister ve bu uç token'sız çağrıldığında `403 CSRF_TOKEN_INVALID` döner
 * (Game ve Review istemcileriyle aynı yöntem).
 */
export async function fetchGameCards(gameIds: readonly string[], signal?: AbortSignal): Promise<GameCard[]> {
  const ids = [...new Set(gameIds)].slice(0, MAX_BATCH_IDS);
  if (ids.length === 0) return [];
  const response = await apiRequest<{ items?: RawGameCard[] }>("/api/v1/game/games/batch", {
    method: "POST",
    credentials: "omit",
    signal,
    cache: "no-store",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ gameIds: ids })
  });
  return (response.items ?? []).flatMap(toGameCard);
}

/** Oyun seçici araması (Game yerel katalog, anonim). */
export async function searchGames(q: string, signal?: AbortSignal): Promise<GameCard[]> {
  const query = new URLSearchParams({ q: q.trim(), size: GAME_SEARCH_SIZE });
  const response = await apiRequest<{ items?: Array<{ game?: RawGameCard }> }>(`/api/v1/game/games/search?${query}`, {
    signal,
    cache: "no-store",
    headers: { Accept: "application/json" }
  });
  return (response.items ?? []).flatMap((item) => toGameCard(item.game));
}
