"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { Pager } from "@/shared/components/ui/pager";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { SearchField } from "@/shared/components/ui/search-field";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { ViewToggle, type ViewMode } from "@/shared/components/ui/view-toggle";
import { cn } from "@/shared/utils/cn";
import { SEARCH_PAGE_SIZE, useContactOwner, useListingSearch, useListingVisuals } from "../hooks/use-lfp-data";
import { activeFilterCount, filtersFromParams, filtersToQuery } from "../schemas/listing-form";
import { lfpErrorKey } from "../services/lfp-errors";
import type { Listing, ListingFilters } from "../types/lfp.types";
import { ListingCard } from "./listing-card";
import { ListingDetail } from "./listing-detail";
import { ListingFiltersPanel } from "./listing-filters";
import { LfpSessionGate, LfpShell } from "./listing-parts";

export function ListingsView() {
  return <LfpSessionGate>{(meId) => <ListingsScreen meId={meId} />}</LfpSessionGate>;
}

/**
 * Oyun Arkadaşı İlanları (11.01; LFP-10, LFP-11, LFP-16). Yalnız açık ilanlar listelenir; süzgeçler ve arama adres çubuğundadır
 * (paylaşılabilir, geri/ileri çalışır). Kendi ilanında "Mesaj Gönder" yerine "Düzenle" vardır.
 */
function ListingsScreen({ meId }: Readonly<{ meId: string }>) {
  const t = useTranslations("Lfp");
  const params = useSearchParams();
  const router = useRouter();
  const paramKey = params.toString();
  const filters = useMemo(() => filtersFromParams(new URLSearchParams(paramKey)), [paramKey]);
  const [gameTitle, setGameTitle] = useState<string | null>(null);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const page = Math.max(1, Number.parseInt(params.get("page") ?? "", 10) || 1);
  const view: ViewMode = params.get("view") === "list" ? "list" : "grid";
  const search = useListingSearch(filters, page);
  // Görünüm de adres çubuğunda tutulur; süzgeç ve sayfa değişiminde korunur.
  // Boş sorgu verilmez: next-intl boş nesneye de "?" ekler ve adres "/takim-bul?" olur.
  const query = useCallback((next: ListingFilters, nextPage: number, nextView: ViewMode) => {
    const values = {
      ...filtersToQuery(next),
      ...(nextPage > 1 ? { page: String(nextPage) } : {}),
      ...(nextView === "list" ? { view: nextView } : {})
    };
    return Object.keys(values).length > 0 ? values : undefined;
  }, []);
  const pageCount = Math.max(1, Math.ceil(search.total / SEARCH_PAGE_SIZE));
  // Süzgeç değişince sayfa numarası adrese yazılmaz, yani ilk sayfaya dönülür.
  const goToPage = useCallback(
    (next: number) =>
      router.replace({ pathname: "/find-team", query: query(filters, next, view) }, { scroll: true }),
    [router, query, filters, view]
  );
  // İlan azalıp bulunulan sayfa kalmadıysa son sayfaya gidilir.
  const beyondLast = !search.loading && !search.error && search.total > 0 && page > pageCount;
  useEffect(() => {
    if (beyondLast) goToPage(pageCount);
  }, [beyondLast, pageCount, goToPage]);
  const visuals = useListingVisuals(search.items, meId);
  const contact = useContactOwner();

  const apply = useCallback(
    (next: ListingFilters, title?: string | null) => {
      if (title !== undefined) setGameTitle(title);
      router.replace({ pathname: "/find-team", query: query(next, 1, view) }, { scroll: false });
    },
    [router, query, view]
  );

  const [draft, setDraft] = useState(filters.q ?? "");
  const [draftFor, setDraftFor] = useState(filters.q ?? "");
  if (draftFor !== (filters.q ?? "")) {
    setDraftFor(filters.q ?? "");
    setDraft(filters.q ?? "");
  }
  useEffect(() => {
    if (draft.trim() === (filters.q ?? "")) return;
    const timer = setTimeout(() => apply({ ...filters, q: draft.trim() || undefined }), 400);
    return () => clearTimeout(timer);
  }, [draft, filters, apply]);

  const [detailId, setDetailId] = useState<string | null>(null);
  const detail = search.items.find((item) => item.id === detailId) ?? null;
  const count = activeFilterCount(filters);
  // Adresten gelen ikincil filtre gizli kalmasın: seçim yapılmadıkça, biri etkinse alan açık başlar.
  const [moreChoice, setMoreChoice] = useState<boolean | null>(null);
  const hiddenCount = [filters.hourFrom, filters.hourTo, filters.micRequired, filters.skillLevel, filters.role].filter((value) => value !== undefined).length;
  const more = moreChoice ?? hiddenCount > 0;
  const shownGameTitle = filters.gameId ? gameTitle ?? search.items.find((item) => item.gameId === filters.gameId)?.gameTitle ?? null : null;

  const onContact = (listing: Listing) => {
    void contact.contact(listing);
  };

  return (
    <LfpShell section="active" title={t("active.title")}>
      <div className="space-y-5">
        <section aria-label={t("filters.title")} className="space-y-3 rounded-panel border border-border bg-surface p-4">
          <div className="flex items-center justify-between gap-2 lg:hidden">
            <button
              type="button"
              onClick={() => setFiltersOpen((open) => !open)}
              aria-expanded={filtersOpen}
              aria-controls="lfp-filters-body"
              className={buttonClass("secondary", "md", "lg:hidden")}
            >
              <Icon name="filter" className="size-4" />
              {t("filters.title")}
              {count > 0 ? <span className="rounded-full bg-primary px-2 text-xs font-bold text-primary-foreground">{count}</span> : null}
            </button>
          </div>
          <div id="lfp-filters-body" className={cn(!filtersOpen && "max-lg:hidden")}>
            <ListingFiltersPanel
              more={more}
              filters={filters}
              gameTitle={shownGameTitle}
              onChange={apply}
              search={
                <SearchField
                  className="min-w-0 sm:col-span-2"
                  label={t("active.search")}
                  showLabel
                  placeholder={t("active.searchPlaceholder")}
                  maxLength={100}
                  value={draft}
                  onChange={(event) => setDraft(event.target.value)}
                />
              }
            />
          </div>
          <div className={cn("flex items-center justify-between gap-3", !filtersOpen && "max-lg:hidden")}>
            <button type="button" onClick={() => setMoreChoice(!more)} aria-expanded={more} className={buttonClass("ghost", "sm")}>
              <Icon name="filter" className="size-4" />
              {t(more ? "filters.less" : "filters.more")}
              {!more && hiddenCount > 0 ? <span className="rounded-full bg-primary px-2 text-xs font-bold text-primary-foreground">{hiddenCount}</span> : null}
            </button>
            {count > 0 ? (
              <button type="button" onClick={() => apply({ q: filters.q }, null)} className={buttonClass("ghost", "sm", "text-brand-text")}>
                {t("filters.clear")}
              </button>
            ) : null}
          </div>
        </section>

        <section aria-labelledby="lfp-results-title" className="min-w-0 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 id="lfp-results-title" className="font-display text-lg font-semibold">
              {search.loading ? t("active.loadingCount") : t("active.count", { count: search.total })}
            </h2>
            <ViewToggle
              value={view}
              onChange={(next) => router.replace({ pathname: "/find-team", query: query(filters, page, next) }, { scroll: false })}
              groupLabel={t("view.label")}
              gridLabel={t("view.grid")}
              listLabel={t("view.list")}
            />
          </div>

          {search.loading ? (
            <CardSkeleton label={t("states.loading")} view={view} />
          ) : search.error ? (
            <div role="alert" className="rounded-panel border border-primary/50 bg-surface px-6 py-10 text-center">
              <Icon name="info" className="mx-auto size-8 text-brand-text" />
              <p className="mt-3 text-sm text-text-secondary">{t(`errors.${lfpErrorKey(search.error)}`)}</p>
              <button type="button" onClick={search.reload} className={buttonClass("secondary", "md", "mt-5")}>
                <Icon name="refresh" className="size-4" />
                {t("states.retry")}
              </button>
            </div>
          ) : search.total === 0 ? (
            <div className="flex flex-col items-center rounded-panel border border-dashed border-border bg-surface px-6 py-12 text-center">
              <span className="inline-flex size-14 items-center justify-center rounded-full bg-surface-elevated text-text-secondary">
                <Icon name="usersRound" className="size-7" />
              </span>
              <h3 className="mt-4 font-display text-lg font-semibold">{count > 0 || filters.q ? t("active.noMatchTitle") : t("active.emptyTitle")}</h3>
              <p className="mt-1.5 max-w-sm text-sm text-text-secondary">{count > 0 || filters.q ? t("active.noMatchBody") : t("active.emptyBody")}</p>
            </div>
          ) : (
            <ul className={cn("grid gap-4", view === "grid" && "lg:grid-cols-2 xl:grid-cols-3")}>
              {search.items.map((listing) => (
                <li key={listing.id} className="flex min-w-0">
                  <ListingCard
                    layout={view}
                    listing={listing}
                    owner={listing.ownerId === meId ? visuals.self(t("form.you")) : visuals.owner(listing.ownerId)}
                    game={visuals.game(listing)}
                    mine={listing.ownerId === meId}
                    contacting={contact.pending === listing.id}
                    contactError={contact.error?.listingId === listing.id ? t(`errors.${contact.error.key}`) : null}
                    onContact={onContact}
                    onOpen={(item) => setDetailId(item.id)}
                  />
                </li>
              ))}
            </ul>
          )}

          {!search.loading && !search.error && search.total > 0 ? <Pager page={Math.min(page, pageCount)} pageCount={pageCount} onChange={goToPage} /> : null}
        </section>
      </div>
      {detail ? (
        <ModalDialog title={t("mine.detailTitle")} onClose={() => setDetailId(null)} closeLabel={t("filters.close")} size="lg">
          <ListingDetail
            listing={detail}
            owner={detail.ownerId === meId ? visuals.self(t("form.you")) : visuals.owner(detail.ownerId)}
            game={visuals.game(detail)}
            action={{
              mine: detail.ownerId === meId,
              contacting: contact.pending === detail.id,
              contactError: contact.error?.listingId === detail.id ? t(`errors.${contact.error.key}`) : null,
              onContact
            }}
          />
        </ModalDialog>
      ) : null}
    </LfpShell>
  );
}

function CardSkeleton({ label, view }: Readonly<{ label: string; view: ViewMode }>) {
  return (
    <div role="status" aria-live="polite">
      <span className="sr-only">{label}</span>
      <div aria-hidden="true" className={cn("grid gap-4", view === "grid" && "lg:grid-cols-2 xl:grid-cols-3")}>
        {Array.from({ length: SEARCH_PAGE_SIZE }, (_, index) => (
          <div key={index} className={cn(view === "grid" ? "h-64" : "h-40", "animate-pulse rounded-panel border border-border bg-surface motion-reduce:animate-none")} />
        ))}
      </div>
    </div>
  );
}
