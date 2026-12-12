"use client";

import type { ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { useCardContext } from "../hooks/use-card-context";
import { useFeedFilters } from "../hooks/use-feed-filters";
import { usePagedList } from "../hooks/use-paged-list";
import { useResource } from "../hooks/use-resource";
import { fetchFeed } from "../services/content-api";
import { EMPTY_FILTERS, feedQuery, hasActiveFilters } from "../services/content-query";
import type { ContentCard, ContentLocale } from "../types/content.types";
import { FeaturedCard, NewsCard, type CardContext } from "./content-card";
import { ContentTabs, CreateActions, NewsHero } from "./content-frame";
import { EmptyState, ErrorState, LoadMore, LoadingCards, SectionHeading } from "./content-ui";
import { NewsFilters } from "./news-filters";

/**
 * Haberler ve duyurular ana sayfası (CONT-12/13). Filtre yokken editoryal düzen: öne çıkan haber ve tam genişlik son haberler
 * ızgarası. Resmî duyurular ayrı sekmede listelenir (aynı listeyi ana sayfada tekrar göstermeyiz). Filtre ya da arama varken
 * tek sonuç ızgarası. Bütün veri herkese açık akıştan gelir (misafir dahil).
 */
export function NewsHomeScreen() {
  const t = useTranslations("Content.home");
  const locale = useLocale() as ContentLocale;
  const { filters, key, setFilters } = useFeedFilters("/news");
  const filtered = hasActiveFilters(filters);

  const featured = useResource(filtered ? null : `featured:${locale}`, (signal) =>
    fetchFeed(feedQuery(EMPTY_FILTERS, locale, { featured: true, limit: 1 }), signal)
  );
  const latest = usePagedList<ContentCard>(`latest:${locale}:${key}`, (cursor, signal) =>
    fetchFeed(feedQuery(filters, locale, { cursor }), signal)
  );

  const lead = featured.data?.items[0] ?? null;
  const latestItems = latest.items.filter((card) => card.id !== lead?.id);
  const context = useCardContext([...(lead ? [lead] : []), ...latestItems]);

  return (
    <div>
      <NewsHero />
      <ContentTabs />
      <NewsFilters filters={filters} categories={context.categories} onChange={setFilters} />
      {filtered ? (
        <Results list={latest} items={latestItems} context={context} title={t("results")} filtered />
      ) : (
        <div className="space-y-8">
          {lead ? (
            <section aria-labelledby="featured-title">
              <SectionHeading id="featured-title" icon="star" title={t("featured")} />
              <FeaturedCard card={lead} context={context} />
            </section>
          ) : null}
          <Results
            list={latest}
            items={latestItems}
            context={context}
            title={t("latest")}
            action={
              <Link href={{ pathname: "/news", query: { type: "NEWS" } }} className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-brand-text hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
                {t("allNews")}
                <Icon name="arrowRight" className="size-4" />
              </Link>
            }
          />
        </div>
      )}
    </div>
  );
}

function Results({
  list,
  items,
  context,
  title,
  action,
  filtered = false
}: {
  list: ReturnType<typeof usePagedList<ContentCard>>;
  items: ContentCard[];
  context: CardContext;
  title: string;
  action?: ReactNode;
  filtered?: boolean;
}) {
  const t = useTranslations("Content.home");
  return (
    <section aria-labelledby="latest-title" aria-busy={list.loading}>
      <SectionHeading id="latest-title" icon="fileText" title={title} action={action} />
      {list.loading ? (
        <LoadingCards count={6} layout="tiles" />
      ) : list.error ? (
        <ErrorState error={list.error} retry={list.reload} />
      ) : items.length === 0 ? (
        filtered ? (
        <EmptyState icon="search" title={t("noResultsTitle")} description={t("noResultsDescription")} />
      ) : (
        <EmptyState title={t("emptyTitle")} description={t("emptyDescription")}>
          <CreateActions />
        </EmptyState>
      )
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {items.map((card) => (
            <li key={card.id} className="min-w-0">
              <NewsCard card={card} context={context} />
            </li>
          ))}
        </ul>
      )}
      <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
    </section>
  );
}
