"use client";
import { useState, type FormEvent } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { hardwareApi } from "../services/hardware-api";
import { useHardwareQuery } from "../hooks/use-hardware-query";
import { dealCategories, dealSorts, type DealCategory, type DealSort } from "../types/hardware";
import { DealDetail, DealFacts } from "./deal-detail";
import { DealPostForm } from "./deal-form";
import { ovalPrimaryButton, panel, HardwareEmpty, HardwareError, HardwareHeading, HardwareLoading, HardwarePagination } from "./hardware-ui";

/** Kampanyalar: kullanıcı gönderili forum. Fiyat/bağlantı kullanıcı beyanıdır; liste ve detay oturum gerektirir. */
export function CampaignsScreen() {
  const t = useTranslations("Hardware");
  const format = useFormatter();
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
  const [selected, setSelected] = useState<string>();
  const [creating, setCreating] = useState(false);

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

  return <>
    <HardwareHeading title={t("campaigns.title")} description={t("deals.description")} />
    <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_17rem]">
      <section className="min-w-0 space-y-4">
        <div className="flex flex-wrap items-end gap-3">
          <form className="min-w-0 flex-1 basis-56" onSubmit={onSearch} role="search">
            <SearchField key={q} label={t("deals.search")} name="q" placeholder={t("deals.search")} defaultValue={q} maxLength={80} />
          </form>
          <Select aria-label={t("deals.categoryFilter")} className="w-full sm:w-56" value={category ?? ""} onChange={(value) => go({ category: value as DealCategory | "", page: 0 })}
            options={[{ value: "", label: t("deals.allCategories") }, ...dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))]} />
          {result.data ? <button type="button" className={ovalPrimaryButton} onClick={() => setCreating(true)}><Icon name="plus" className="size-4" />{t("deals.create")}</button> : null}
        </div>
        <div role="group" aria-label={t("deals.sortLabel")} className="flex flex-wrap gap-2">
          {dealSorts.map((value) => <button key={value} type="button" aria-pressed={sort === value}
            className={`min-h-11 rounded-control border px-4 text-sm font-semibold ${sort === value ? "border-primary bg-surface-elevated text-text-primary" : "border-border text-text-secondary hover:text-text-primary"}`}
            onClick={() => go({ sort: value, page: 0 })}>{t(`deals.sorts.${value}`)}</button>)}
        </div>
        {result.data ? <p className="text-sm text-text-secondary">{t("deals.results", { count: result.data.totalElements })}</p> : null}
        {result.loading && !result.data ? <HardwareLoading /> : null}
        <HardwareError error={result.error} retry={result.reload} />
        {result.data?.items.length === 0 ? <HardwareEmpty title={t("deals.emptyTitle")} description={t("deals.emptyDescription")} /> : null}
        {result.data?.items.map((post) => <article className={`${panel} p-5 sm:p-6`} key={post.id}>
          <p className="text-xs text-text-secondary">{t(`deals.categories.${post.category}`)} · <time dateTime={post.createdAt}>{format.dateTime(new Date(post.createdAt), { dateStyle: "medium" })}</time>{post.mine ? ` · ${t("deals.mine")}` : ""}</p>
          <h2 className="mt-1 break-words font-display text-xl font-semibold">
            <button type="button" className="min-h-11 text-start hover:underline" onClick={() => setSelected(post.id)}>{post.title}</button>
          </h2>
          <p className="mt-2 line-clamp-3 break-words text-sm leading-6 text-text-secondary">{post.body}</p>
          <div className="mt-3"><DealFacts post={post} /></div>
          <p className="mt-3 text-xs text-text-secondary">{t("deals.upvote", { count: post.upvoteCount })} · {t("deals.commentCount", { count: post.commentCount })}</p>
        </article>)}
        {result.data ? <HardwarePagination page={page} totalPages={result.data.totalPages} onPage={(next) => go({ page: next })} /> : null}
      </section>
      <aside className="space-y-5">
        <section className={`${panel} p-5`}>
          <h2 className="font-display text-lg font-semibold">{t("campaigns.aboutTitle")}</h2>
          <p className="mt-3 text-sm leading-6 text-text-secondary">{t("deals.notice")}</p>
        </section>
      </aside>
    </div>
    {selected ? <DealDetail postId={selected} onClose={() => setSelected(undefined)} onChanged={result.reload} /> : null}
    {creating ? <DealPostForm onClose={() => setCreating(false)} onSaved={() => { setCreating(false); result.reload(); }} /> : null}
  </>;
}
