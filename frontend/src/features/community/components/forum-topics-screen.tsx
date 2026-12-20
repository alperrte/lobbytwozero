"use client";

import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useGames } from "../hooks/use-directory";
import { useFollowLookup } from "../hooks/use-forum-follow";
import { usePagedList } from "../hooks/use-paged-list";
import { usePublishHandoff } from "../hooks/use-publish-handoff";
import { useResource } from "../hooks/use-resource";
import { useViewer } from "../hooks/use-viewer";
import { fetchForum, fetchPostPage } from "../services/community-api";
import { statusOf } from "../services/community-errors";
import { rememberLastList } from "../services/feed-query";
import { buildPostQuery, isUuid } from "../services/post-query";
import { emptyFilters, hasActiveFilters, type Forum, type PostFilters } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { BackToFeedLink, buttonClass, chipClass, EmptyBlock, ErrorBlock, panel, primaryButtonClass } from "./community-ui";
import { ForumFollowButton } from "./forum-follow-button";
import { GameCover } from "./game-picker";
import { PostFilterBar } from "./post-filters";
import { PostList } from "./post-list";

/** Yedek konu başlığının en çok karakter sayısı (aşılırsa son karakter "…" olur). */
const TOPIC_TITLE_MAX = 90;

/** Başlıksız (V186 öncesi açılmış) konu için yedek başlık: gövdenin ilk satırı kısaltılarak gösterilir. */
export function topicTitle(body: string | null, max = TOPIC_TITLE_MAX): string {
  const first = (body ?? "").trim().split("\n")[0]?.trim() ?? "";
  return first.length > max ? `${first.slice(0, max - 1)}…` : first;
}

/**
 * Oyun forumu sayfası: üstte oyunun kapağı ve adı, forum başlığı ve açıklaması, takip düğmesi, takipçi sayısı ve "Yeni konu";
 * altta forumun konuları akıştakiyle AYNI gönderi kartlarıyla (konu başlığı, metin, görseller, oylar, yorumlar) ve aynı
 * sıralama seçenekleriyle listelenir. Konular `GET /posts?forumId=` ile gelir (konu = gönderi). Eski forum adresleri aynıdır.
 *
 * Forum `useResource` ile okunur (takip durumu kişiye özel olduğundan oturum netleşince); geçersiz kimlik ya da 404/400
 * "bulunamadı" ekranı verir, diğer hatalar yeniden denenebilir hata bloğudur. Liste `usePagedList` (anlık görüntülü, imleçli)
 * ile gelir; süzgeçler yerel durumdadır (adrese yazılmaz). Son açılan liste "geri" bağlantısı için kaydedilir.
 */
export function ForumTopicsScreen({ forumId }: { forumId: string }) {
  const t = useTranslations("Community");
  const viewer = useViewer();
  const valid = isUuid(forumId);
  // Takip durumu (followedByMe) kişiye özeldir: oturum durumu netleşince okunur.
  const forum = useResource(valid && viewer.status !== "loading" ? `forum:${forumId}:${viewer.status}` : null, (signal) =>
    fetchForum(forumId, signal)
  );
  const [filters, setFilters] = useState<PostFilters>(emptyFilters);
  const key = valid && viewer.status !== "loading" ? `topics:${forumId}:${viewer.status}:${buildPostQuery(filters, { forumId })}` : null;
  const list = usePagedList(key, (cursor, signal) => fetchPostPage(buildPostQuery(filters, { forumId, cursor }), signal), {
    snapshot: true
  });
  const revealId = usePublishHandoff(!list.loading);
  const filtered = hasActiveFilters(filters);
  useEffect(() => {
    if (valid) rememberLastList({ kind: "forum", forumId });
  }, [valid, forumId]);

  if (!valid || statusOf(forum.error) === 404 || statusOf(forum.error) === 400) {
    return (
      <div>
        <h1 className="sr-only">{t("forums.title")}</h1>
        <EmptyBlock title={t("forum.notFoundTitle")} description={t("forum.notFoundBody")}>
          <Link href="/community" className={buttonClass}>
            {t("forum.backToFeed")}
          </Link>
        </EmptyBlock>
      </div>
    );
  }

  return (
    <div>
      <BackToFeedLink className="mb-3" />

      {forum.data ? (
        <ForumHeader forum={forum.data} />
      ) : forum.error ? (
        <ErrorBlock error={forum.error} retry={forum.reload} />
      ) : (
        <div role="status" className={cn(panel, "mb-5 h-40 motion-safe:animate-pulse")}>
          <span className="sr-only">{t("state.loading")}</span>
        </div>
      )}

      <PostFilterBar filters={filters} onChange={setFilters} options={{ dates: true }} />
      <PostList
        list={list}
        viewer={viewer}
        revealId={revealId}
        emptyTitle={filtered ? t("feed.emptyFilteredTitle") : t("forum.emptyTitle")}
        emptyDescription={filtered ? t("feed.emptyFilteredBody") : t("forum.emptyBody")}
        emptyAction={filtered ? undefined : <NewTopicLink forumId={forumId} primary />}
      />
    </div>
  );
}

/** Forum başlığı kartı: kapak, oyun bağlantısı, ad, açıklama, takip düğmesi, "Yeni konu" ve takipçi sayısı (yerel takip kaydıyla). */
function ForumHeader({ forum }: { forum: Forum }) {
  const t = useTranslations("Community");
  const viewer = useViewer();
  const lookup = useFollowLookup();
  const game = useGames([forum.gameId]);
  const card = forum.gameId ? game(forum.gameId) : null;
  const { followerCount } = lookup(forum);

  return (
    <header className={cn(panel, "mb-5 overflow-hidden")}>
      <div className="flex flex-col gap-4 p-4 sm:flex-row sm:items-start sm:gap-5 sm:p-5">
        <GameCover url={card?.coverUrl ?? null} className="h-32 w-full sm:h-28 sm:w-48" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            {card?.title && forum.gameId ? (
              <Link
                href={{ pathname: "/games/[gameId]", params: { gameId: forum.gameId } }}
                className="rounded-control text-sm font-semibold text-brand-text hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                {card.title}
              </Link>
            ) : null}
            {forum.status === "HIDDEN" ? <span className={cn(chipClass, "border-warning/60 text-text-primary")}>{t("forum.hidden")}</span> : null}
          </div>
          <h1 className="mt-1 break-words font-display text-2xl font-semibold leading-tight text-text-primary">{forum.title}</h1>
          <p className="mt-2 max-w-prose whitespace-pre-wrap break-words text-sm leading-6 text-text-secondary">
            {forum.description ?? t("forum.noDescription")}
          </p>
          <div className="mt-4 flex flex-wrap items-center gap-3">
            <ForumFollowButton forum={forum} viewer={viewer} />
            <NewTopicLink forumId={forum.id} />
            <span className="inline-flex items-center gap-1.5 text-sm tabular-nums text-text-secondary">
              <CommunityIcon name="forum" className="size-4" />
              {t("panel.followers", { count: followerCount })}
            </span>
          </div>
        </div>
      </div>
    </header>
  );
}

/** "Yeni konu": forum başlığında ikincil, boş forumda birincil eylem. */
function NewTopicLink({ forumId, primary = false }: { forumId: string; primary?: boolean }) {
  const t = useTranslations("Community");
  return (
    <Link href={{ pathname: "/community/forums/[forumId]/new", params: { forumId } }} className={primary ? primaryButtonClass : buttonClass}>
      <CommunityIcon name="plus" className="size-4" />
      {t("forum.newTopic")}
    </Link>
  );
}
