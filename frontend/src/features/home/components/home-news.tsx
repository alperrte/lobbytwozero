"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { NewsPostCard } from "@/features/content/components/news-post-card";
import { useCardContext } from "@/features/content/hooks/use-card-context";
import { useResource } from "@/features/content/hooks/use-resource";
import { useViewer } from "@/features/content/hooks/use-viewer";
import { fetchFeed } from "@/features/content/services/content-api";
import { EMPTY_FILTERS, feedQuery } from "@/features/content/services/content-query";
import type { ContentCard, ContentLocale } from "@/features/content/types/content.types";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";

const COUNT = 3;

/**
 * Son haberler (herkese açık akış, misafir dahil; resmî duyurular rozetle aynı akışta). Boşsa ya da hata olursa bölüm
 * gizlenir. Kart, Topluluk → Haberler akışındakiyle aynıdır (oy ve yorum sayısı dahil); yazar ve oyun bilgisi aynı kart
 * bağlamından gelir, ek ayrıntı uydurulmaz. Oy ya da silme sonucu yalnız bu listede yerel olarak yansıtılır.
 */
export function HomeNews() {
  const t = useTranslations("Home.news");
  const locale = useLocale() as ContentLocale;
  const feed = useResource(`home-news:${locale}`, (signal) => fetchFeed(feedQuery(EMPTY_FILTERS, locale, { limit: COUNT }), signal));
  const viewer = useViewer();
  const [changed, setChanged] = useState<Record<string, ContentCard | null>>({});
  const items = (feed.data?.items.slice(0, COUNT) ?? []).flatMap((card) => {
    const next = changed[card.id];
    return next === null ? [] : [next ?? card];
  });
  const context = useCardContext(items);

  if (feed.error || (feed.data && items.length === 0)) return null;

  return (
    <section aria-labelledby="home-news-title" className="home-reveal">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id="home-news-title" className="font-display text-2xl font-semibold text-text-primary sm:text-3xl">
            {t("title")}
          </h2>
          <p className="mt-2 text-text-secondary">{t("lead")}</p>
        </div>
        <Link href="/community/news" className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-brand-text hover:underline">
          {t("all")}
          <Icon name="arrowRight" className="size-4" />
        </Link>
      </div>
      {feed.data ? (
        <ul className="mt-6 grid gap-4 md:grid-cols-2 2xl:grid-cols-3">
          {items.map((card) => (
            <li key={card.id}>
              <NewsPostCard
                card={card}
                context={context}
                viewer={viewer}
                onChange={(next) => setChanged((current) => ({ ...current, [next.id]: next }))}
                onRemoved={(id) => setChanged((current) => ({ ...current, [id]: null }))}
              />
            </li>
          ))}
        </ul>
      ) : (
        <ul aria-hidden="true" className="mt-6 grid gap-4 md:grid-cols-2 2xl:grid-cols-3">
          {Array.from({ length: COUNT }, (_, index) => (
            <li key={index} className="space-y-3 rounded-panel border border-border bg-surface p-4">
              <div className="aspect-video rounded-panel bg-surface-elevated motion-safe:animate-pulse" />
              <div className="h-5 w-3/4 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
              <div className="h-4 w-1/2 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
