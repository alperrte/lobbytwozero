"use client";

import { useRef } from "react";
import { useTranslations } from "next-intl";
import { GameCard } from "@/features/game/components/game-card";
import { useGameResource } from "@/features/game/hooks/use-game-resource";
import type { DiscoveryPage } from "@/features/game/types/game";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";

const PAGE_SIZE = 12;

/**
 * Editörün seçtikleri (herkese açık popüler uç). Yatay kayan şerit: dokunmatikte parmakla, masaüstünde oklarla ya da klavye
 * odağıyla gezilir. Liste boşsa ya da istek başarısız olursa bölüm tamamen gizlenir; sayfa bozulmaz. Trend iddiası yoktur.
 */
export function HomePopular() {
  const t = useTranslations("Home.popular");
  const result = useGameResource<DiscoveryPage>({ kind: "popular", page: 0, size: PAGE_SIZE }, { refreshOnFocus: false });
  const list = useRef<HTMLUListElement>(null);

  if (result.error || (result.data && result.data.items.length === 0)) return null;

  const scroll = (direction: 1 | -1) => {
    const node = list.current;
    if (!node) return;
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    node.scrollBy({ left: direction * node.clientWidth * 0.85, behavior: reduced ? "auto" : "smooth" });
  };

  return (
    <section aria-labelledby="home-popular-title" className="home-reveal">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id="home-popular-title" className="font-display text-2xl font-semibold text-text-primary sm:text-3xl">
            {t("title")}
          </h2>
          <p className="mt-2 text-text-secondary">{t("lead")}</p>
        </div>
        <div className="flex items-center gap-2">
          <button type="button" onClick={() => scroll(-1)} aria-label={t("previous")} className={buttonClass("secondary", "sm", "w-9 px-0 max-md:hidden")}>
            <Icon name="arrowLeft" className="size-4" />
          </button>
          <button type="button" onClick={() => scroll(1)} aria-label={t("next")} className={buttonClass("secondary", "sm", "w-9 px-0 max-md:hidden")}>
            <Icon name="arrowRight" className="size-4" />
          </button>
          <Link href="/games" className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-brand-text hover:underline">
            {t("all")}
            <Icon name="arrowRight" className="size-4" />
          </Link>
        </div>
      </div>
      {result.data ? (
        <ul
          ref={list}
          aria-label={t("list")}
          className="mt-6 flex snap-x snap-mandatory gap-4 overflow-x-auto pb-3 [scrollbar-width:thin] [&>li]:w-64 [&>li]:shrink-0 [&>li]:snap-start sm:[&>li]:w-72"
        >
          {result.data.items.map((item, index) => (
            <GameCard key={item.game.gameId} item={item} view="grid" rank={item.editorialRank ?? index + 1} />
          ))}
        </ul>
      ) : (
        <ul aria-hidden="true" className="mt-6 flex gap-4 overflow-hidden pb-3">
          {Array.from({ length: 4 }, (_, index) => (
            <li key={index} className="w-64 shrink-0 overflow-hidden rounded-panel border border-border bg-surface sm:w-72">
              <div className="aspect-video bg-surface-elevated motion-safe:animate-pulse" />
              <div className="space-y-3 p-4">
                <div className="h-5 w-3/4 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
                <div className="h-4 w-1/2 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
