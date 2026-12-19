"use client";
import { useCallback, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { hardwareApi } from "../services/hardware-api";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import { dealCategories, dealSorts, type DealCategory, type DealPost, type DealSort } from "../types/hardware";
import { ViewToggle } from "@/shared/components/ui/view-toggle";
import { DealCard, DealCardSkeleton, type DealView } from "./deal-card";
import { DealReportForm } from "./deal-form";
import { DealToast } from "./deal-toast";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { FilterToolbar } from "@/shared/components/ui/filter-toolbar";
import { ovalButton, HardwareEmpty, HardwareError, HardwarePagination } from "./hardware-ui";

/**
 * Kampanyalar: kullanıcı gönderili forum; liste ve detay oturum gerektirir. Araç çubuğu katalogla ortaktır: kategori ve
 * sıralama aşağı açılan paneldedir, görünür sonuç sayısı yoktur (ekran okuyucuya nazik duyuru yapılır).
 */
export function CampaignsScreen() {
  const t = useTranslations("Hardware");
  const search = useSearchParams();
  const router = useRouter();
  const number = Number(search.get("page"));
  const page = Number.isInteger(number) && number >= 0 && number <= 10000 ? number : 0;
  const sortParam = search.get("sort");
  const sort: DealSort = dealSorts.find((value) => value === sortParam) ?? "NEW";
  const categoryParam = search.get("category");
  const category: DealCategory | undefined = dealCategories.find((value) => value === categoryParam);
  const q = (search.get("q") ?? "").slice(0, 80);
  const result = useHardwareQuery(`deals:${sort}:${category ?? ""}:${q}:${page}`, (signal) => hardwareApi.dealPosts({ sort, category, q: q || undefined, page }, signal), true, "deals");
  const [view, setView] = useState<DealView>("grid");
  const [deleting, setDeleting] = useState<DealPost>();
  const [reporting, setReporting] = useState<string>();
  const [toast, setToast] = useState<string>();
  const clearToast = useCallback(() => setToast(undefined), []);
  const remove = useHardwareMutation();
  const [panelOpen, setPanelOpen] = useState(false);
  const filtered = Boolean(category || q || sort !== "NEW");
  const activeFilters = (category ? 1 : 0) + (sort === "NEW" ? 0 : 1);

  function go(next: { sort?: DealSort; category?: DealCategory | ""; q?: string; page?: number }) {
    const merged = { sort, category: category ?? "", q, page, ...next };
    const query: Record<string, string> = {};
    if (merged.sort !== "NEW") query.sort = merged.sort;
    if (merged.category) query.category = merged.category;
    if (merged.q) query.q = merged.q;
    if (merged.page) query.page = String(merged.page);
    router.push({ pathname: "/hardware/campaigns", query }, { scroll: false });
  }
  function onSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    go({ q: String(new FormData(event.currentTarget).get("q") ?? "").trim(), page: 0 });
  }
  const gridClass = view === "grid" ? "grid gap-4 @xl:grid-cols-2 @4xl:grid-cols-3 @6xl:grid-cols-4" : "grid gap-4";

  return <div className="@container min-w-0 space-y-5">
    <h1 className="sr-only">{t("campaigns.title")}</h1>
    <FilterToolbar
      filter={{ open: panelOpen, onToggle: () => setPanelOpen((open) => !open), panelId: "deal-filter-panel", label: t("catalog.filters"), count: activeFilters }}
      search={<form onSubmit={onSearch} role="search">
        <SearchField key={q} label={t("deals.search")} name="q" placeholder={t("deals.search")} defaultValue={q} maxLength={80} />
      </form>}
      actions={result.data ? <Link href="/hardware/campaigns/new" className={ovalButtonClass({ variant: "primary", size: "compact" })}><Icon name="plus" className="size-4" />{t("deals.create")}</Link> : null}
      views={<div className="w-44 shrink-0"><ViewToggle value={view} onChange={setView} groupLabel={t("deals.viewLabel")} gridLabel={t("catalog.grid")} listLabel={t("catalog.list")} fill /></div>}
      panel={<div className="mt-3 flex flex-wrap items-end gap-4 rounded-2xl border border-border bg-surface p-4">
        <div className="grid w-full gap-1.5 sm:w-60">
          <span id="deal-filter-category" className="text-sm font-medium">{t("deals.categoryFilter")}</span>
          <Select aria-labelledby="deal-filter-category" value={category ?? ""} onChange={(value) => go({ category: value as DealCategory | "", page: 0 })}
            options={[{ value: "", label: t("deals.allCategories") }, ...dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))]} />
        </div>
        <div className="grid w-full gap-1.5 sm:w-60">
          <span id="deal-filter-sort" className="text-sm font-medium">{t("deals.sortLabel")}</span>
          <Select aria-labelledby="deal-filter-sort" value={sort} onChange={(value) => go({ sort: value as DealSort, page: 0 })}
            options={dealSorts.map((value) => ({ value, label: t(`deals.sorts.${value}`) }))} />
        </div>
        {filtered ? <button type="button" className={ovalButtonClass({ variant: "outline", size: "compact" })} onClick={() => go({ sort: "NEW", category: "", q: "", page: 0 })}>{t("deals.clearFilters")}</button> : null}
      </div>}
    />
    <p role="status" aria-live="polite" className="sr-only">{result.data ? t("deals.results", { count: result.data.totalElements }) : ""}</p>

    {result.loading && !result.data ? <div className={gridClass} aria-busy="true" aria-label={t("common.loading")}>
      {Array.from({ length: view === "grid" ? 8 : 4 }, (_, index) => <DealCardSkeleton key={index} view={view} />)}
    </div> : null}
    <HardwareError error={result.error} retry={result.reload} />
    {result.data?.items.length === 0 ? <div className="space-y-3">
      <HardwareEmpty title={t(filtered ? "deals.filteredEmptyTitle" : "deals.emptyTitle")} description={t(filtered ? "deals.filteredEmptyDescription" : "deals.emptyDescription")} />
      {filtered ? <button type="button" className={ovalButton} onClick={() => go({ sort: "NEW", category: "", q: "", page: 0 })}>{t("deals.clearFilters")}</button> : null}
    </div> : null}
    {result.data?.items.length ? <div className={gridClass}>
      {result.data.items.map((post) => <DealCard key={post.id} post={post} view={view}
        onEdit={(target) => router.push({ pathname: "/hardware/campaigns/[dealId]/edit", params: { dealId: target.id } })} onDelete={setDeleting} onReport={(target) => setReporting(target.id)} />)}
    </div> : null}
    {result.data ? <HardwarePagination page={page} totalPages={result.data.totalPages} onPage={(next) => go({ page: next })} /> : null}

    {reporting ? <DealReportForm postId={reporting} onClose={() => setReporting(undefined)} /> : null}
    {deleting ? <ConfirmDialog tone="danger" title={t("deals.deleteTitle")} description={t("deals.deleteDescription")}
      confirmLabel={t(remove.pending ? "common.deleting" : "common.confirmDelete")} cancelLabel={t("common.cancel")} busy={remove.pending}
      onCancel={() => setDeleting(undefined)}
      onConfirm={async () => {
        const done = await remove.run(async () => { await hardwareApi.deleteDealPost(deleting); return true; });
        if (done) { setDeleting(undefined); result.reload(); setToast(t("deals.toast.deleted")); }
      }}>
      <HardwareError error={remove.error} messages={{ 409: { title: t("deals.errors.conflictTitle"), description: t("deals.errors.staleDescription") } }} />
    </ConfirmDialog> : null}
    {toast ? <DealToast message={toast} onDone={clearToast} /> : null}
  </div>;
}
