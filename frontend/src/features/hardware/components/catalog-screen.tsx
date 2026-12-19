"use client";
import { useEffect, useRef, useState } from "react";
import { useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { ViewToggle } from "@/shared/components/ui/view-toggle";
import { catalogCategories, type Category } from "../types/hardware";
import { isCategory } from "../schemas/hardware";
import { technicalQueryKeys } from "../schemas/spec-profile";
import { useCatalogLocation } from "../hooks/use-catalog-location";
import { useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { HardwareEmpty, HardwareError, HardwarePagination } from "./hardware-ui";
import { FilterToolbar } from "@/shared/components/ui/filter-toolbar";
import { CatalogFilters, type FilterValues } from "./catalog-filters";
import { CatalogProductCard } from "./catalog-product-card";
import { HardwareProductVisual } from "./hardware-product-visual";
import styles from "./catalog-styles";

const primaryCategories = catalogCategories;
export function CatalogScreen() {
  const t = useTranslations("Hardware");
  const { search, query, update } = useCatalogLocation();
  // Panel açık/kapalı durumu burada tutulur; panel kapalıyken de bağlı kaldığı için form alanları kaybolmaz.
  const [panelOpen, setPanelOpen] = useState(false);
  const [list, setList] = useState(false);
  const searchKey = search.toString();
  const savedQuery = search.get("q") ?? "";
  const [draft, setDraft] = useState({ value: savedQuery, base: searchKey });
  if (draft.base !== searchKey) setDraft({ value: savedQuery, base: searchKey });
  const draftValue = draft.base === searchKey ? draft.value : savedQuery;
  const searchTimer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  useEffect(() => {
    if (draftValue === savedQuery) return;
    const timer = setTimeout(() => update({ q: draftValue, page: "0" }), 400);
    searchTimer.current = timer;
    return () => clearTimeout(timer);
  }, [draftValue, savedQuery, update]);
  const discoveryQuery = new URLSearchParams(query);
  discoveryQuery.set("discovery", "true");
  if (!catalogCategories.includes(discoveryQuery.get("category") as Category)) discoveryQuery.delete("category");
  const result = useHardwareQuery(`catalog:${discoveryQuery}`, (signal) => hardwareApi.products(`?${discoveryQuery}`, signal), true, discoveryQuery.get("category") ?? "all");
  const rawCategory = search.get("category");
  const category = isCategory(rawCategory) && catalogCategories.includes(rawCategory) ? rawCategory : undefined;
  // Açılır liste seçenekleri kategori başına bir kez yüklenir; form her sorgu değişiminde yeniden kurulsa da tekrar istenmez.
  const filterOptions = useHardwareQuery(`filter-options:${category ?? "none"}`, (signal) => hardwareApi.filterOptions(category, signal));
  // Aynı alanın en az/en fazla çifti tek filtre sayılır.
  const activeFilters = new Set(["brand", "brandId", ...technicalQueryKeys].filter((key) => search.get(key)).map((key) => key.replace(/^(min|max)(?=[A-Z])/, "").replace(/^brand$/, "brandId"))).size;
  const apply = (values: FilterValues) => {
    clearTimeout(searchTimer.current);
    update({ ...values, q: draftValue, category: category ?? "" }, true);
    setPanelOpen(false);
  };
  function chooseCategory(value: string) {
    // Üretici listesi kategoriye özgüdür; kategori değişince eski üretici ve teknik filtreler bırakılır.
    clearTimeout(searchTimer.current);
    update({ q: draftValue, category: value }, true);
  }
  const filters = <CatalogFilters key={query} category={category} search={new URLSearchParams(search.toString())} filterOptions={filterOptions} onApply={apply} />;
  return <div className={styles.catalog}>
    <h1 className="sr-only">{t("catalog.title")}</h1>
    {/* Dar ekranda şerit yatay kayar; Chrome kısmen görünen düğmeye odaklanınca kaydırmaz. Odaktaki kategori tam görünür yapılır. */}
    <nav aria-label={t("catalog.categories")} className={styles.categories} onFocus={(event) => event.target.scrollIntoView({ block: "nearest", inline: "nearest" })}>
      {primaryCategories.map((item) => <button type="button" className={styles.category} aria-pressed={category === item} key={item} onClick={() => chooseCategory(category === item ? "" : item)}><HardwareProductVisual category={item} variant="category" /><span>{t(`categories.${item}`)}</span></button>)}
    </nav>
    <section className={styles.results} aria-label={t("visual.results")}>
      <FilterToolbar
        filter={{ open: panelOpen, onToggle: () => setPanelOpen((open) => !open), panelId: "catalog-filter-panel", label: t("catalog.filters"), count: activeFilters }}
        search={<SearchField label={t("catalog.search")} maxLength={160} placeholder={t("catalog.search")} value={draftValue} onChange={(event) => setDraft({ value: event.target.value, base: searchKey })} />}
        views={<div className="w-44 shrink-0"><ViewToggle value={list ? "list" : "grid"} onChange={(mode) => setList(mode === "list")} groupLabel={t("catalog.view")} gridLabel={t("catalog.grid")} listLabel={t("catalog.list")} fill /></div>}
        panel={<div className={styles.filterPanel}>{filters}</div>}
      />
      {/* Görünür sonuç sayısı kaldırıldı; ekran okuyucu kullanıcıları sonuç değişince nazik (polite) duyuru alır. */}
      <p role="status" aria-live="polite" className="sr-only">{result.data ? t("catalog.results", { count: result.data.totalElements }) : ""}</p>
      <div className="mt-3">
        {result.loading && !result.data ? <div className={styles.grid} role="status" aria-label={t("common.loading")}>{Array.from({ length: 6 }, (_, index) => <div className={styles.loadingCard} key={index}><div /><span /><span /><span /></div>)}</div> : null}
        {result.error ? <div className={styles.errorState}><HardwareError error={result.error} retry={result.reload} /></div> : null}
        {result.data?.items.length === 0 && !result.loading ? <div className={styles.emptyState}><HardwareEmpty title={t("catalog.emptyTitle")} description={t("catalog.emptyDescription")} /></div> : null}
        <div className={list ? styles.list : styles.grid} data-testid="catalog-grid" data-stale={result.loading && Boolean(result.data)} aria-busy={result.loading}>{result.data?.items.map((product) => <CatalogProductCard key={product.id} product={product} />)}</div>
        {result.data ? <HardwarePagination page={result.data.page} totalPages={result.data.totalPages} onPage={(page) => {
          clearTimeout(searchTimer.current);
          update({ q: draftValue, page: draftValue === savedQuery ? String(page) : "0" });
        }} /> : null}
      </div>
    </section>
  </div>;
}
