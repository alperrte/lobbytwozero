"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useLocale, useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { ViewToggle } from "@/shared/components/ui/view-toggle";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { useAdultVerified } from "../hooks/use-adult-verified";
import { useGameResource } from "../hooks/use-game-resource";
import { catalogueSize, lastPageIndex, sanitizedDiscoveryQuery } from "../services/discovery-query";
import { defaultCurrencyForLocale } from "../services/price-markets";
import type { CatalogStatus, DiscoveryPage } from "../types/game";
import { GameCardList, GameCardSkeletons, type CatalogueView } from "./game-card";
import { GameEditorsPicks } from "./game-editors-picks";
import { GameActiveFilters, GameFilters, GameFiltersButton, gameFiltersPanelId } from "./game-filters";
import { GameSectionNav } from "./game-section-nav";
import { controlClass, GameStatus } from "./game-status";
import { cn } from "@/shared/utils/cn";
import { EmptyState, gameScopeClass, Pagination } from "./game-ui";

type CatalogueTab = "all" | "picks";
const tabIds: readonly CatalogueTab[] = ["all", "picks"];
const clearAll = { q: "", genre: "", platform: "", language: "", earlyAccess: "", releasedAfter: "", releasedBefore: "", popularOnly: "", minRating: "", discountedOnly: "", page: "" };

function parsePage(value: string | null): number {
  const page = Number(value ?? 0);
  return Number.isInteger(page) && page >= 0 && page <= 10000 ? page : 0;
}

/**
 * Boş liste nedenleri ayrı anlatılır: arama, filtre, senkron sürüyor, indeks dolu ama sınıflandırılmamış, katalog tamamen boş.
 * Katalog durumu (herkese açık) yalnız filtresiz boş listede sorulur; alınamazsa genel boş mesajı gösterilir.
 */
function EmptyResults({ params, filtered, navigate }: { params: URLSearchParams; filtered: boolean; navigate: (changes: Record<string, string>) => void }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const status = useGameResource<CatalogStatus>({ kind: "catalogStatus" }, { refreshOnFocus: false });
  if (filtered) {
    const query = params.get("q") ?? "";
    const onlySearch = Boolean(query) && !["genre", "platform", "language", "earlyAccess", "releasedAfter", "releasedBefore", "popularOnly", "minRating", "discountedOnly"].some((key) => params.get(key));
    return <EmptyState title={onlySearch ? t("emptySearch", { query }) : t("emptyFilters")} action={<button type="button" className={controlClass} onClick={() => navigate(clearAll)}>{t("clearFilters")}</button>} />;
  }
  const data = status.data;
  if (!data) return <EmptyState title={t("emptyCatalogue")} />;
  const number = new Intl.NumberFormat(locale);
  const counts = { indexed: number.format(data.indexedEntries), main: number.format(data.mainGameEntries) };
  if (data.syncStatus === "RUNNING") return <EmptyState title={t("syncRunningHint", counts)} />;
  if (data.indexedEntries > 0) return <EmptyState title={t("emptyUnclassifiedHint", counts)} />;
  return <EmptyState title={t("emptyCatalogueAll")} />;
}

function Results({ params, view, page, navigate }: { params: URLSearchParams; view: CatalogueView; page: number; navigate: (changes: Record<string, string>) => void }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const adultVerified = useAdultVerified();
  const { query, errors } = sanitizedDiscoveryQuery(params, defaultCurrencyForLocale(locale));
  query.set("page", String(page));
  // Yaşı doğrulanmamış kullanıcıda +18 isteği sunucuya gönderilmez (sunucu zaten yok sayar); URL'deki değer korunur ve ipucu gösterilir.
  const wantsAdult = params.get("includeAdult") === "true";
  if (!adultVerified) query.delete("includeAdult");
  const result = useGameResource<DiscoveryPage>({ kind: "discovery", query: query.toString() });
  const filtered = ["q", "genre", "platform", "language", "earlyAccess", "releasedAfter", "releasedBefore", "popularOnly", "minRating", "discountedOnly"].some((key) => params.get(key));
  const data = result.data;
  // Esas alınan sunucu yanıtıdır: doğrulama geri alınmışsa iddia ≤60 sn gecikebilir ve yanıt includeAdultApplied=false döner.
  const adultNotApplied = wantsAdult && (!adultVerified || data?.includeAdultApplied === false);
  return <>
    {adultNotApplied && <p role="note" className="mb-4 text-sm text-text-secondary">{t("adultNotApplied")} <Link href="/profile/settings" className="inline-flex min-h-11 items-center text-brand-text underline-offset-4 hover:underline">{t("adultVerifyLink")}</Link></p>}
    {errors.length > 0 && <p role="alert" className="mb-4 text-sm text-brand-text">{t(errors[0] === "dateRange" ? "filterErrors.dateRange" : "filterErrors.minRating")} {t("filterNotSent")}</p>}
    {result.loading && <GameCardSkeletons view={view} />}
    <GameStatus error={result.error} loading={false} onRetry={result.reload} />
    {data && data.items.length === 0 && page > 0 && data.totalElements > 0 && <EmptyState title={t("pageOutOfRange")} action={<button type="button" className={controlClass} onClick={() => navigate({ page: String(lastPageIndex(data.totalElements)) })}>{t("lastPage")}</button>} />}
    {data && !(data.items.length === 0 && page > 0 && data.totalElements > 0) && <>
      <p role="status" className="mb-4 text-sm text-text-secondary">{t("total", { count: data.totalElements })}</p>
      {data.items.length === 0
        ? <EmptyResults params={params} filtered={filtered} navigate={navigate} />
        : <GameCardList items={data.items} view={view} />}
      <Pagination page={page} size={catalogueSize} totalElements={data.totalElements} onChange={(next) => navigate({ page: next ? String(next) : "" })} />
    </>}
  </>;
}

export function GameCatalogue() {
  const t = useTranslations("Game");
  const params = useSearchParams();
  const router = useRouter();
  const urlParams = new URLSearchParams(params.toString());
  const query = params.get("q") ?? "";
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [search, setSearch] = useState({ query, draft: query });
  if (search.query !== query) setSearch({ query, draft: query });
  const draft = search.query === query ? search.draft : query;
  const tab: CatalogueTab = tabIds.includes(params.get("tab") as CatalogueTab) ? (params.get("tab") as CatalogueTab) : "all";
  const view: CatalogueView = params.get("view") === "list" ? "list" : "grid";
  const page = parsePage(params.get("page"));
  const sortValue = ["TITLE", "RELEASE_DATE", "POPULARITY", "RATING"].includes(params.get("sort") ?? "") ? params.get("sort")! : "TITLE";
  const direction = params.get("direction") === "DESC" ? "DESC" : "ASC";

  function navigate(changes: Record<string, string>) {
    const next = new URLSearchParams(params.toString());
    for (const [key, value] of Object.entries(changes)) { if (value) next.set(key, value); else next.delete(key); }
    // Ayrık seçimler (filtre, sıra, sayfa, görünüm) geçmişe yazılır; geri/ileri tuşları adım adım gezer.
    router.push({ pathname: "/games", query: Object.fromEntries(next) }, { scroll: false });
  }
  useEffect(() => {
    if (draft === query) return;
    const timeout = setTimeout(() => {
      const next = new URLSearchParams(params.toString());
      if (draft.trim()) next.set("q", draft.trim()); else next.delete("q");
      next.delete("page");
      router.replace({ pathname: "/games", query: Object.fromEntries(next) }, { scroll: false });
    }, 300);
    return () => clearTimeout(timeout);
  }, [draft, query, params, router]);

  return <div className={cn("space-y-8", gameScopeClass)}>
    <header className="space-y-3">
      <h1 className="font-display text-3xl font-semibold text-balance sm:text-5xl">{t("catalogue")}</h1>
      <p className="max-w-prose text-text-secondary">{t("catalogueDescription")}</p>
    </header>
    <GameSectionNav current={tab} />
    <div className="space-y-6">
      <div className="flex flex-wrap items-end gap-4">
        {tab === "all" && <SearchField className="flex-1 basis-64 text-sm" label={t("search")} showLabel maxLength={128} value={draft} onChange={(event) => setSearch({ query, draft: event.target.value })} />}
        {tab === "all" && <>
          <div className="flex min-w-44 flex-col gap-2 text-sm"><span aria-hidden="true">{t("sort")}</span><Select aria-label={t("sort")} value={sortValue} onChange={(value) => navigate({ sort: value === "TITLE" ? "" : value, page: "" })}
            options={[{ value: "TITLE", label: t("sortTitle") }, { value: "RELEASE_DATE", label: t("releaseDate") }, { value: "POPULARITY", label: t("sortPopularity") }, { value: "RATING", label: t("rating") }]} /></div>
          <div className="flex min-w-36 flex-col gap-2 text-sm"><span aria-hidden="true">{t("direction")}</span><Select aria-label={t("direction")} value={direction} onChange={(value) => navigate({ direction: value === "ASC" ? "" : value, page: "" })} options={[{ value: "ASC", label: t("ascending") }, { value: "DESC", label: t("descending") }]} /></div>
        </>}
        <div className="ms-auto flex items-end gap-3">
          {tab === "all" && <GameFiltersButton params={urlParams} open={filtersOpen} onToggle={() => setFiltersOpen(!filtersOpen)} panelId={gameFiltersPanelId} />}
          <div className="w-44"><ViewToggle fill value={view} onChange={(value) => navigate({ view: value === "grid" ? "" : value })} groupLabel={t("viewMode")} gridLabel={t("viewGrid")} listLabel={t("viewList")} /></div>
        </div>
      </div>
      {tab === "all" && <>
        <GameFilters params={urlParams} onApply={navigate} open={filtersOpen} />
        <GameActiveFilters params={urlParams} onChange={navigate} />
        <Results params={urlParams} view={view} page={page} navigate={navigate} />
      </>}
      {tab === "picks" && <GameEditorsPicks page={page} view={view} onPage={(next) => navigate({ page: next ? String(next) : "" })} />}
    </div>
  </div>;
}
