"use client";

import { useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { useAuthors, useGames } from "../hooks/use-directory";
import { useResource } from "../hooks/use-resource";
import { useViewer } from "../hooks/use-viewer";
import { fetchPost } from "../services/community-api";
import { statusOf } from "../services/community-errors";
import { lastVisitedList } from "../services/feed-query";
import { isUuid } from "../services/post-query";
import type { PostView } from "../types/community.types";
import { CommentsSection } from "./comments-section";
import { CommunityFrame } from "./community-frame";
import { buttonClass, EmptyBlock, ErrorBlock, LoadingBlock } from "./community-ui";
import { PostCard } from "./post-card";
import { PostEditor } from "./post-editor";

/**
 * Gönderi detayı: tam metin, tam boyutlu görsel bağlantıları, yorumlar ve (sahip için) düzenleme. Bulunamayan, silinmiş,
 * gizli ya da engelli içerik aynı 404 ile gelir ve aynı mesajla gösterilir (varlığı sızdırılmaz). `?comment={id}` (bildirimden
 * yorum bağlantısı) hedef yorumu zinciriyle yorumların üstünde gösterir, oraya kaydırır ve kısa süre vurgular.
 *
 * Gönderi `useResource` ile okunur (anahtar oturum durumunu içerir; oturum netleşene dek istek atılmaz). Geçersiz kimlik ya da
 * 404/400 "bulunamadı" ekranıdır; diğer hatalar yeniden denenebilir hata bloğudur. Yorumlar yalnız görünür gönderide açılır.
 */
export function PostDetailScreen({ postId }: { postId: string }) {
  const t = useTranslations("Community");
  const viewer = useViewer();
  const valid = isUuid(postId);
  // Kişiye özel alanlar (likedByMe, gizli gönderi sahipliği) için oturum durumu netleşince okunur.
  const key = valid && viewer.status !== "loading" ? `post:${postId}:${viewer.status}` : null;
  const post = useResource(key, (signal) => fetchPost(postId, signal));

  if (!valid || statusOf(post.error) === 404 || statusOf(post.error) === 400) {
    return (
      <CommunityFrame title={t("detail.title")} description={t("detail.description")}>
        <EmptyBlock title={t("detail.notFoundTitle")} description={t("detail.notFoundBody")}>
          <Link href="/community" className={buttonClass}>
            {t("detail.backToFeed")}
          </Link>
        </EmptyBlock>
      </CommunityFrame>
    );
  }

  return (
    <CommunityFrame title={t("detail.title")} description={t("detail.description")}>
      {post.loading || viewer.status === "loading" ? <LoadingBlock rows={2} /> : null}
      {post.error ? <ErrorBlock error={post.error} retry={post.reload} /> : null}
      {post.data ? <DetailBody post={post.data} onPost={post.set} /> : null}
    </CommunityFrame>
  );
}

/**
 * Detay gövdesi: "geri" bağlantısı (son açılan liste: akış ya da gönderinin forumu), kart ya da (sahibi için) düzenleyici ve
 * yorumlar. Düzenle yalnız sahibine gösterilir (arayüz ipucu; sunucu sahipliği denetler); `?edit=1` düzenleyiciyi açar.
 * Yorum sayacı değişince gönderi yerinde güncellenir.
 */
function DetailBody({ post, onPost }: { post: PostView; onPost: (post: PostView) => void }) {
  const t = useTranslations("Community");
  const viewer = useViewer();
  const router = useRouter();
  const params = useSearchParams();
  const [editing, setEditing] = useState(params.get("edit") === "1");
  const requestedComment = params.get("comment");
  const focusCommentId = requestedComment && isUuid(requestedComment) ? requestedComment : null;
  const author = useAuthors(
    [post.authorId, post.repostOf?.authorId],
    viewer.status === "authenticated"
  );
  const game = useGames([post.gameId, post.repostOf?.gameId]);
  const isOwner = viewer.accountId === post.authorId;
  // Geri: son açılan liste (akış kapsamı ve süzgeçleriyle ya da forum sayfası); liste anlık görüntüsü kaydırma konumunu geri getirir.
  const [last] = useState(lastVisitedList);
  const toForum = last?.kind !== "feed" && post.forumId !== null;
  const back = toForum
    ? ({ pathname: "/community/forums/[forumId]", params: { forumId: post.forumId as string } } as const)
    : ({ pathname: "/community", query: last?.kind === "feed" ? last.query : {} } as const);

  return (
    <div>
      <Link href={back} className="mb-4 inline-flex min-h-11 items-center text-sm font-medium text-text-secondary hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
        ← {toForum ? t("detail.backToForum") : t("detail.backToFeed")}
      </Link>

      {editing && isOwner ? (
        <PostEditor
          post={post}
          onCancel={() => setEditing(false)}
          onDone={(fresh) => {
            onPost(fresh);
            setEditing(false);
          }}
        />
      ) : (
        <PostCard
          post={post}
          viewer={viewer}
          lookups={{ author, game }}
          detail
          onEdit={() => setEditing(true)}
          onChange={onPost}
          onRemoved={() => router.replace(back)}
        />
      )}

      {post.status === "VISIBLE" ? (
        <CommentsSection
          postId={post.id}
          viewer={viewer}
          focusCommentId={focusCommentId}
          onCountChange={(delta) => onPost({ ...post, commentCount: Math.max(0, post.commentCount + delta) })}
        />
      ) : null}
    </div>
  );
}
