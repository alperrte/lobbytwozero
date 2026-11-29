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
import { DealCard, DealCardSkeleton, type DealView } from "./deal-card";
import { DealReportForm } from "./deal-form";
import { DealToast } from "./deal-toast";
import { ovalButton, ovalPrimaryButton, HardwareEmpty, HardwareError, HardwarePagination } from "./hardware-ui";

const viewButton = (active: boolean) => `inline-flex size-11 items-center justify-center focus-visible:outline-2 focus-visible:outline-focus ${active ? "bg-primary text-primary-foreground" : "bg-surface text-text-secondary hover:bg-surface-elevated"}`;

/** Kampanyalar: kullanıcı gönderili forum; liste ve detay oturum gerektirir. */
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
  const filtered = Boolean(category || q || sort !== "NEW");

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
    <header className="flex flex-wrap items-center gap-x-4 gap-y-3">
      <span className="inline-flex size-11 shrink-0 items-center justify-center rounded-control border border-border bg-surface text-primary"><Icon name="tag" className="size-5" /></span>
      <div className="min-w-0 flex-1">
        <h1 className="font-display text-2xl font-semibold leading-tight sm:text-3xl">{t("campaigns.title")}</h1>
        <p className="text-sm text-text-secondary">{t("deals.headerDescription")}</p>
      </div>
      {result.data ? <Link href="/hardware/campaigns/new" className={`${ovalPrimaryButton} w-full sm:w-auto`}><Icon name="plus" className="size-4" />{t("deals.create")}</Link> : null}
    </header>

    <div className="flex flex-wrap items-center gap-3">
      <form className="min-w-0 w-full @md:w-72" onSubmit={onSearch} role="search">
        <SearchField key={q} label={t("deals.search")} name="q" placeholder={t("deals.search")} defaultValue={q} maxLength={80} />
      </form>
      <Select aria-label={t("deals.categoryFilter")} className="w-full @md:w-52" value={category ?? ""} onChange={(value) => go({ category: value as DealCategory | "", page: 0 })}
        options={[{ value: "", label: t("deals.allCategories") }, ...dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))]} />
      <Select aria-label={t("deals.sortLabel")} className="w-full @md:w-52" value={sort} onChange={(value) => go({ sort: value as DealSort, page: 0 })}
        options={dealSorts.map((value) => ({ value, label: t(`deals.sorts.${value}`) }))} />
      <div className="ms-auto flex items-center gap-3">
        {result.data ? <p className="text-sm text-text-secondary" role="status">{t("deals.results", { count: result.data.totalElements })}</p> : null}
        {filtered ? <button type="button" className={ovalButton} onClick={() => go({ sort: "NEW", category: "", q: "", page: 0 })}>{t("deals.clearFilters")}</button> : null}
        <div role="group" aria-label={t("deals.viewLabel")} className="inline-flex overflow-hidden rounded-control border border-control-border">
          <button type="button" className={viewButton(view === "grid")} aria-pressed={view === "grid"} aria-label={t("deals.viewGrid")} onClick={() => setView("grid")}>
            <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true"><rect x="3" y="3" width="7" height="7" /><rect x="14" y="3" width="7" height="7" /><rect x="3" y="14" width="7" height="7" /><rect x="14" y="14" width="7" height="7" /></svg>
          </button>
          <button type="button" className={viewButton(view === "list")} aria-pressed={view === "list"} aria-label={t("deals.viewList")} onClick={() => setView("list")}>
            <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg>
          </button>
        </div>
      </div>
    </div>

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
