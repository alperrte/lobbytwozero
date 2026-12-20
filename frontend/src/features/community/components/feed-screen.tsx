"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { usePagedList } from "../hooks/use-paged-list";
import { usePublishHandoff } from "../hooks/use-publish-handoff";
import { useLoginRedirect } from "../hooks/use-login-redirect";
import { useViewer } from "../hooks/use-viewer";
import { fetchPostPage } from "../services/community-api";
import { feedFiltersFromParams, feedQuery, feedScopeFromParams, rememberLastList } from "../services/feed-query";
import { buildPostQuery, isInvalidRange } from "../services/post-query";
import { hasActiveFilters, type PostFilters } from "../types/community.types";
import { CommunityFrame, NewPostLink } from "./community-frame";
import { CommunityIcon } from "./community-icons";
import { buttonClass, EmptyBlock, ModalDialog, primaryButtonClass } from "./community-ui";
import { ForumsPanel } from "./forums-panel";
import { PostFilterBar } from "./post-filters";
import { PostList } from "./post-list";

/**
 * Topluluk akışı: genel gönderiler ve görünür oyun forumlarının konuları TEK akışta, seçilen sıralamayla karışık listelenir
 * (forum konuları ayrı blokta toplanmaz; kartta forum adı görünür). "Takip ettiklerim" yalnız takip edilen forumların
 * konularıdır ve sunucuda süzülür (sayfalama ve sıralamayla uyumlu). Kapsam ve süzgeçler adreste tutulur; gönderi detayından
 * dönünce yüklenmiş liste ve kaydırma konumu bellek içi anlık görüntüden gelir. Sağda "Oyun Forumları" paneli (mobilde çekmece).
 */
export function FeedScreen() {
  const t = useTranslations("Community");
  const viewer = useViewer();
  const router = useRouter();
  const goLogin = useLoginRedirect();
  const params = useSearchParams();
  const get = (key: string) => params.get(key);
  const scope = feedScopeFromParams(get);
  const filters = feedFiltersFromParams(get);
  const [panelOpen, setPanelOpen] = useState(false);
  const guestFollowing = scope === "FOLLOWING" && viewer.status === "guest";
  const query = buildPostQuery(filters, { scope });
  // Kişiye özel alanlar (likedByMe, takip) için oturum durumu netleşince okunur; misafirin takip akışı istenmez.
  const key = viewer.status === "loading" || guestFollowing ? null : `feed:${viewer.status}:${query}`;
  const list = usePagedList(key, (cursor, signal) => fetchPostPage(buildPostQuery(filters, { scope, cursor }), signal), {
    snapshot: true
  });
  const filtered = hasActiveFilters(filters);
  // Paylaşım sonrası: liste sunucudan okunup hazır olunca yükleme katmanı kalkar ve yeni gönderi yumuşakça belirir.
  const revealId = usePublishHandoff(!list.loading);

  const feedSearch = params.toString();
  useEffect(() => {
    const get = (key: string) => new URLSearchParams(feedSearch).get(key);
    rememberLastList({ kind: "feed", query: feedQuery(feedScopeFromParams(get), feedFiltersFromParams(get)) });
  }, [feedSearch]);

  /** Süzgeç değişimi adrese yazılır (kaydırma korunur); liste anahtarı değişince yeniden yüklenir. */
  function setFilters(next: PostFilters) {
    router.replace({ pathname: "/community", query: feedQuery(scope, next) }, { scroll: false });
  }

  /** "Takip ettiklerim" akışının içeriği takiple değişir: yalnız bu görünümde liste yeniden istenir. */
  function onFollowChange() {
    if (scope === "FOLLOWING") list.reload();
  }

  const emptyTitle = scope === "FOLLOWING" && !filtered ? t("feed.emptyFollowingTitle") : filtered ? t("feed.emptyFilteredTitle") : t("feed.emptyTitle");
  const emptyDescription =
    scope === "FOLLOWING" && !filtered
      ? t("feed.emptyFollowingBody")
      : filtered
        ? isInvalidRange(filters)
          ? t("filters.invalidRange")
          : t("feed.emptyFilteredBody")
        : t("feed.emptyBody");

  return (
    <CommunityFrame title={t("feed.title")} headingHidden action={<NewPostLink inline />}>
      <div className="lg:grid lg:grid-cols-[minmax(0,1fr)_19rem] lg:items-start lg:gap-6 xl:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="min-w-0">
          <button type="button" className={`${buttonClass} mb-4 w-full justify-between lg:hidden`} onClick={() => setPanelOpen(true)} aria-haspopup="dialog">
            <span className="inline-flex items-center gap-2">
              <CommunityIcon name="forum" className="size-5 text-brand-text" />
              {t("panel.title")}
            </span>
            <span className="text-xs font-medium text-text-secondary">{t("panel.openHint")}</span>
          </button>

          {guestFollowing ? (
            <EmptyBlock title={t("feed.followingLoginTitle")} description={t("feed.followingLoginBody")}>
              <button type="button" className={primaryButtonClass} onClick={goLogin}>
                {t("feed.followingLogin")}
              </button>
            </EmptyBlock>
          ) : (
            <>
              <PostFilterBar key={scope} filters={filters} onChange={setFilters} />
              <PostList
                list={list}
                viewer={viewer}
                revealId={revealId}
                emptyTitle={emptyTitle}
                emptyDescription={emptyDescription}
                emptyAction={
                  scope === "FOLLOWING" && !filtered ? (
                    <button type="button" className={`${buttonClass} lg:hidden`} onClick={() => setPanelOpen(true)}>
                      {t("panel.browse")}
                    </button>
                  ) : undefined
                }
                // Yeni yeniden paylaşım yalnız "Tümü + En yeni + süzgeçsiz" görünümünde başa eklenir; diğerlerinde sıralamaya uymazdı.
                onReposted={(post) => {
                  if (scope === "ALL" && filters.sort === "NEWEST" && !filtered) list.prepend(post);
                }}
              />
            </>
          )}
        </div>

        <aside aria-label={t("panel.title")} className="hidden lg:sticky lg:top-24 lg:block">
          <ForumsPanel viewer={viewer} onFollowChange={onFollowChange} />
        </aside>
      </div>

      <ModalDialog open={panelOpen} onClose={() => setPanelOpen(false)} title={t("panel.title")}>
        <ForumsPanel viewer={viewer} onFollowChange={onFollowChange} bare />
      </ModalDialog>
    </CommunityFrame>
  );
}
