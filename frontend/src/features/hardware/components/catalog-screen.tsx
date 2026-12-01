"use client";
import { useEffect, useRef, useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { catalogCategories, type Category } from "../types/hardware";
import { isCategory } from "../schemas/hardware";
import { technicalQueryKeys } from "../schemas/spec-profile";
import { useCatalogLocation } from "../hooks/use-catalog-location";
import { useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { HardwareDialog, HardwareEmpty, HardwareError, HardwarePagination } from "./hardware-ui";
import { CatalogFilters, type FilterValues } from "./catalog-filters";
import { CatalogIcon } from "./catalog-icons";
import { CatalogProductCard } from "./catalog-product-card";
import { HardwareProductVisual } from "./hardware-product-visual";
import styles from "./catalog-styles";

const primaryCategories = catalogCategories;
export function CatalogScreen() {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const { search, query, update } = useCatalogLocation();
  const [filterOpen, setFilterOpen] = useState(false);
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
    setFilterOpen(false);
  };
  function chooseCategory(value: string) {
    // Üretici listesi kategoriye özgüdür; kategori değişince eski üretici ve teknik filtreler bırakılır.
    clearTimeout(searchTimer.current);
    update({ q: draftValue, category: value }, true);
  }
  const filters = <CatalogFilters key={query} category={category} search={new URLSearchParams(search.toString())} filterOptions={filterOptions} onApply={apply} />;
  return <div className={styles.catalog}>
    <h1 className="sr-only">{t("catalog.title")}</h1>
    <nav aria-label={t("catalog.categories")} className={styles.categories}>
      {primaryCategories.map((item) => <button type="button" className={styles.category} aria-pressed={category === item} key={item} onClick={() => chooseCategory(category === item ? "" : item)}><HardwareProductVisual category={item} variant="category" /><span>{t(`categories.${item}`)}</span></button>)}
    </nav>
    <div className={styles.body} data-filters={panelOpen ? "open" : "collapsed"}>
      <aside id="catalog-filter-panel" className={styles.filterPanel} hidden={!panelOpen}>{filters}</aside>
      <section className={styles.results} aria-label={t("visual.results")}>
        <div className={styles.toolbar}>
          <button type="button" className={`${styles.action} ${styles.filterToggle}`} aria-expanded={panelOpen} aria-controls="catalog-filter-panel" title={t(panelOpen ? "catalog.hideFilters" : "catalog.showFilters")} onClick={() => setPanelOpen((open) => !open)}>
            <CatalogIcon name="filter" /><span>{t("catalog.filters")}</span>{activeFilters ? <b className={styles.filterCount}>{activeFilters}</b> : null}
          </button>
          <button type="button" className={`${styles.action} ${styles.mobileFilters}`} onClick={() => setFilterOpen(true)}><CatalogIcon name="filter" />{t("catalog.filters")}{activeFilters ? <b className={styles.filterCount}>{activeFilters}</b> : null}</button>
          <SearchField className={styles.search} label={t("catalog.search")} maxLength={160} placeholder={t("catalog.search")} value={draftValue} onChange={(event) => setDraft({ value: event.target.value, base: searchKey })} />
          <div className={styles.views} role="group" aria-label={t("catalog.view")}>
            <button type="button" className={styles.viewButton} aria-label={t("catalog.grid")} aria-pressed={!list} onClick={() => setList(false)}><CatalogIcon name="grid" /><span>{t("catalog.grid")}</span></button>
            <button type="button" className={styles.viewButton} aria-label={t("catalog.list")} aria-pressed={list} onClick={() => setList(true)}><CatalogIcon name="list" /><span>{t("catalog.list")}</span></button>
          </div>
          <p role="status" className={styles.resultCount}>{result.data ? <><strong>{format.number(result.data.totalElements)}</strong> {t("visual.productsFound")}</> : t("catalog.title")}</p>
        </div>
        {result.loading && !result.data ? <div className={styles.grid} role="status" aria-label={t("common.loading")}>{Array.from({ length: 6 }, (_, index) => <div className={styles.loadingCard} key={index}><div /><span /><span /><span /></div>)}</div> : null}
        {result.error ? <div className={styles.errorState}><HardwareError error={result.error} retry={result.reload} /></div> : null}
        {result.data?.items.length === 0 && !result.loading ? <div className={styles.emptyState}><HardwareEmpty title={t("catalog.emptyTitle")} description={t("catalog.emptyDescription")} /></div> : null}
        <div className={list ? styles.list : styles.grid} data-testid="catalog-grid" data-stale={result.loading && Boolean(result.data)} aria-busy={result.loading}>{result.data?.items.map((product) => <CatalogProductCard key={product.id} product={product} />)}</div>
        {result.data ? <HardwarePagination page={result.data.page} totalPages={result.data.totalPages} onPage={(page) => {
          clearTimeout(searchTimer.current);
          update({ q: draftValue, page: draftValue === savedQuery ? String(page) : "0" });
        }} /> : null}
      </section>
    </div>
    {filterOpen ? <HardwareDialog title={t("catalog.filters")} onClose={() => setFilterOpen(false)}>{filters}</HardwareDialog> : null}
  </div>;
}
