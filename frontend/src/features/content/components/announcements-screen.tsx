"use client";

import { useLocale, useTranslations } from "next-intl";
import { useCardContext } from "../hooks/use-card-context";
import { useFeedFilters } from "../hooks/use-feed-filters";
import { usePagedList } from "../hooks/use-paged-list";
import { useViewer } from "../hooks/use-viewer";
import { fetchFeed } from "../services/content-api";
import { feedQuery, hasActiveFilters } from "../services/content-query";
import type { ContentCard, ContentLocale } from "../types/content.types";
import { NewsCard } from "./content-card";
import { ContentHeading, ContentTabs, CreateActions } from "./content-frame";
import { EmptyState, ErrorState, LoadMore, LoadingCards } from "./content-ui";
import { NewsFilters } from "./news-filters";

/** Platform (resmî LTZ) duyuruları: yalnız `ANNOUNCEMENT` türü, herkese açık; arama ve diğer filtreler aynen geçerlidir. */
export function AnnouncementsScreen() {
  const t = useTranslations("Content.announcements");
  const locale = useLocale() as ContentLocale;
  const viewer = useViewer();
  const { filters, key, setFilters } = useFeedFilters("/news/announcements");
  const list = usePagedList<ContentCard>(`announcements:${locale}:${key}`, (cursor, signal) =>
    fetchFeed(feedQuery(filters, locale, { cursor, type: "ANNOUNCEMENT" }), signal)
  );
  const context = useCardContext(list.items);
  const filtered = hasActiveFilters(filters);

  return (
    <div>
      <ContentHeading title={t("title")} description={t("description")} actions={viewer.isAdmin ? <CreateActions compact /> : undefined} />
      <ContentTabs />
      <NewsFilters filters={filters} categories={context.categories} onChange={setFilters} lockedType="ANNOUNCEMENT" />
      <section aria-label={t("listLabel")} aria-busy={list.loading}>
        {list.loading ? (
          <LoadingCards count={6} layout="tiles" />
        ) : list.error ? (
          <ErrorState error={list.error} retry={list.reload} />
        ) : list.items.length === 0 ? (
          <EmptyState icon={filtered ? "search" : "shield"} title={filtered ? t("noResults") : t("emptyTitle")} description={filtered ? undefined : t("emptyDescription")} />
        ) : (
          <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {list.items.map((card) => (
              <li key={card.id} className="min-w-0">
                <NewsCard card={card} context={context} headingLevel="h2" />
              </li>
            ))}
          </ul>
        )}
        <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
      </section>
    </div>
  );
}
