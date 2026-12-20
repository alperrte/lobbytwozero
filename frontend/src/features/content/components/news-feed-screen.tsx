"use client";

import { useLocale, useTranslations } from "next-intl";
import { useCardContext } from "../hooks/use-card-context";
import { useFeedFilters } from "../hooks/use-feed-filters";
import { usePagedList } from "../hooks/use-paged-list";
import { useViewer } from "../hooks/use-viewer";
import { fetchFeed } from "../services/content-api";
import { feedQuery, hasActiveFilters } from "../services/content-query";
import { matchGames } from "../services/game-match";
import type { ContentCard, ContentLocale } from "../types/content.types";
import { EmptyState, ErrorState, LoadMore, LoadingCards, roundedScope } from "./content-ui";
import { NewsFilterBar } from "./news-filter-bar";
import { NewsPostCard } from "./news-post-card";
import { OfficialAnnouncementsPanel } from "./official-announcements-panel";

/**
 * Topluluk → Haberler akışı. Haberler solda; resmî duyurular Topluluk'un Oyun Forumları paneli ölçüsünde sağdadır. Her iki
 * liste Content Service'ten yayın tarihine göre en yeniden eskiye gelir. Düzenleme yayın tarihini
 * değiştirmez (yeniden öne çıkmaz). Arama metni oyun adıyla da eşleşir: ilk sayfa istenmeden önce Game Service yerel
 * aramasından eşleşen oyunlar alınır (aynı metin için tek istek, önbellekli) ve akış sorgusuna eklenir. Süzgeç değişince eski
 * istek iptal edilir; geç gelen eski yanıt yeni listeyi ezmez (`usePagedList` anahtarı).
 */
export function NewsFeedScreen() {
  const t = useTranslations("Content.feed");
  const locale = useLocale() as ContentLocale;
  const viewer = useViewer();
  // Süzgeçler adresten okunur (paylaşılabilir); `filtered` boş sonuçta "sonuç yok" ile "henüz haber yok" metnini ayırır.
  const { filters, key, setFilters } = useFeedFilters();
  const filtered = hasActiveFilters(filters);
  // Kişiye özel alan (`myVote`) için oturum durumu netleşince okunur; aynı süzgeçle tek istek.
  const listKey = viewer.status === "loading" ? null : `news:${viewer.status}:${locale}:${key}`;
  const list = usePagedList<ContentCard>(listKey, async (cursor, signal) => {
    // Arama metni oyun adıyla da eşleşir: önce eşleşen oyunlar bulunur, haberler metin VEYA bu oyunlara bağlı olanlar döner.
    const matchGameIds = filters.q ? await matchGames(filters.q, signal) : [];
    const query = feedQuery(filters, locale, { cursor, matchGameIds });
    // Resmî duyurular bu akışta değil sağdaki panelde listelenir; burada yalnız haberler istenir.
    query.set("type", "NEWS");
    return fetchFeed(query, signal);
  });
  // Yazar, oyun ve kategori adları sayfa başına toplu okunur.
  const context = useCardContext(list.items);

  return (
    <section aria-label={t("label")} aria-busy={list.loading} className={`${roundedScope} flex flex-col lg:grid lg:grid-cols-[minmax(0,1fr)_19rem] lg:items-start lg:gap-6 xl:grid-cols-[minmax(0,1fr)_20rem]`}>
      <div className="min-w-0 lg:order-first">
        <NewsFilterBar filters={filters} categories={context.categories} onChange={setFilters} />
      {list.loading ? (
        <LoadingCards count={4} layout="rows" />
      ) : list.error ? (
        <ErrorState error={list.error} retry={list.reload} />
      ) : list.items.length === 0 ? (
        filtered ? (
          <EmptyState icon="search" title={t("noResultsTitle")} description={t("noResultsDescription")} />
        ) : (
          <EmptyState icon="newspaper" title={t("emptyTitle")} description={t("emptyDescription")} />
        )
      ) : (
        <ul className="space-y-4">
          {list.items.map((card) => (
            <li key={card.id} className="min-w-0">
              <NewsPostCard
                card={card}
                context={context}
                viewer={viewer}
                onChange={(next) => list.update(card.id, () => next)}
                onRemoved={list.remove}
              />
            </li>
          ))}
        </ul>
      )}
        <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
      </div>
      <aside className="order-first mb-4 min-w-0 lg:sticky lg:top-24 lg:order-last lg:mb-0">
        <OfficialAnnouncementsPanel />
      </aside>
    </section>
  );
}
