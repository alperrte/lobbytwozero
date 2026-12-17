"use client";

import { useRef, type ReactNode } from "react";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";

type HomeStripProps = {
  titleId: string;
  title: string;
  lead: string;
  allHref: "/games" | "/for-you/games";
  allLabel: string;
  listLabel: string;
  previousLabel: string;
  nextLabel: string;
  /** `true` iken kartlar yerine gizli iskelet gösterilir. */
  loading: boolean;
  /** Şeridin `li` öğeleri (kart). */
  children?: ReactNode;
};

/**
 * Anasayfadaki yatay kayan oyun şeridi: dokunmatikte parmakla, masaüstünde oklarla ya da klavye odağıyla gezilir.
 * Veri çekmez; hangi bölümün gizleneceğine çağıran karar verir.
 */
export function HomeStrip({ titleId, title, lead, allHref, allLabel, listLabel, previousLabel, nextLabel, loading, children }: HomeStripProps) {
  const list = useRef<HTMLUListElement>(null);

  const scroll = (direction: 1 | -1) => {
    const node = list.current;
    if (!node) return;
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    node.scrollBy({ left: direction * node.clientWidth * 0.85, behavior: reduced ? "auto" : "smooth" });
  };

  return (
    <section aria-labelledby={titleId} className="home-reveal">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id={titleId} className="font-display text-2xl font-semibold text-text-primary sm:text-3xl">
            {title}
          </h2>
          <p className="mt-2 text-text-secondary">{lead}</p>
        </div>
        <div className="flex items-center gap-2">
          <button type="button" onClick={() => scroll(-1)} aria-label={previousLabel} className={buttonClass("secondary", "sm", "w-9 px-0 max-md:hidden")}>
            <Icon name="arrowLeft" className="size-4" />
          </button>
          <button type="button" onClick={() => scroll(1)} aria-label={nextLabel} className={buttonClass("secondary", "sm", "w-9 px-0 max-md:hidden")}>
            <Icon name="arrowRight" className="size-4" />
          </button>
          <Link href={allHref} className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-brand-text hover:underline">
            {allLabel}
            <Icon name="arrowRight" className="size-4" />
          </Link>
        </div>
      </div>
      {loading ? (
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
      ) : (
        <ul
          ref={list}
          aria-label={listLabel}
          className="mt-6 flex snap-x snap-mandatory gap-4 overflow-x-auto pb-3 [scrollbar-width:thin] [&>li]:w-64 [&>li]:shrink-0 [&>li]:snap-start sm:[&>li]:w-72"
        >
          {children}
        </ul>
      )}
    </section>
  );
}
