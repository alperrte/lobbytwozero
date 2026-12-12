"use client";

import { useEffect, useId, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { cn } from "@/shared/utils/cn";
import { categoryLabel } from "../hooks/use-card-context";
import { LIMITS, searchIssue } from "../schemas/content.schema";
import { EMPTY_FILTERS, hasActiveFilters } from "../services/content-query";
import type { Category, ContentType, DatePeriod, FeedFilters } from "../types/content.types";
import { GamePicker } from "./game-picker";

/**
 * Akış filtreleri (CONT-12/13): arama, tür, kategori, oyun, tarih ve kampanya durumu. Değerler URL'de tutulur; arama
 * 400 ms gecikmeyle uygulanır ve 2 karakterden kısa metin gönderilmez (sunucu 400 döner). `lockedType` verilirse tür
 * filtresi gösterilmez (ör. resmî duyurular sayfası).
 */
export function NewsFilters({
  filters,
  categories,
  onChange,
  lockedType
}: {
  filters: FeedFilters;
  categories: readonly Category[];
  onChange: (next: FeedFilters) => void;
  lockedType?: ContentType;
}) {
  const t = useTranslations("Content.filters");
  const tType = useTranslations("Content.type");
  const locale = useLocale();
  const hintId = useId();
  const [draft, setDraft] = useState(filters.q);
  const [applied, setApplied] = useState(filters.q);
  // URL dışarıdan değişirse (geri/ileri, temizle) taslak arama metni de eşitlenir.
  if (applied !== filters.q) {
    setApplied(filters.q);
    setDraft(filters.q);
  }
  const issue = searchIssue(draft);

  useEffect(() => {
    if (draft.trim() === filters.q.trim() || issue) return;
    const timer = setTimeout(() => onChange({ ...filters, q: draft.trim() }), 400);
    return () => clearTimeout(timer);
  }, [draft, filters, issue, onChange]);

  const typeOptions = [
    { value: "", label: t("allTypes") },
    ...(["NEWS", "ANNOUNCEMENT", "USER_CONTENT"] as const).map((type) => ({ value: type, label: tType(type) }))
  ];
  // Kategoriler backend'in `kind` alanına göre iki başlık altında: önce platformlar, sonra konular (backend sırası korunur).
  const categoryOptions = [
    { value: "", label: t("allCategories") },
    ...(["PLATFORM", "TOPIC"] as const).flatMap((kind) =>
      categories
        .filter((category) => category.kind === kind)
        .map((category) => ({ value: category.code, label: categoryLabel(category, locale), group: kind === "PLATFORM" ? t("groupPlatforms") : t("groupTopics") }))
    )
  ];
  const periodOptions: Array<{ value: DatePeriod; label: string }> = [
    { value: "", label: t("period.all") },
    { value: "day", label: t("period.day") },
    { value: "week", label: t("period.week") },
    { value: "month", label: t("period.month") },
    { value: "year", label: t("period.year") }
  ];
  const campaignOptions = [
    { value: "", label: t("campaign.all") },
    { value: "ACTIVE", label: t("campaign.ACTIVE") },
    { value: "UPCOMING", label: t("campaign.UPCOMING") },
    { value: "EXPIRED", label: t("campaign.EXPIRED") }
  ];

  return (
    <div className="mb-6 space-y-3">
      <form
        role="search"
        aria-label={t("label")}
        className="flex flex-wrap items-start gap-3"
        onSubmit={(event) => {
          event.preventDefault();
          if (!issue) onChange({ ...filters, q: draft.trim() });
        }}
      >
        <div className="min-w-0 flex-1 basis-64">
          <SearchField
            label={t("search")}
            value={draft}
            maxLength={LIMITS.searchMax}
            placeholder={t("searchPlaceholder")}
            aria-invalid={issue ? true : undefined}
            aria-describedby={issue ? hintId : undefined}
            onChange={(event) => setDraft(event.target.value)}
          />
          {issue ? (
            <p id={hintId} className="mt-1.5 text-xs text-brand-text">
              {t(`searchIssue.${issue}`, { min: LIMITS.searchMin, max: LIMITS.searchMax })}
            </p>
          ) : null}
        </div>
        {lockedType ? null : (
          <div className="min-w-36 flex-1 basis-36 sm:flex-none">
            <Select aria-label={t("type")} value={filters.type} onChange={(value) => onChange({ ...filters, type: value as ContentType | "" })} options={typeOptions} />
          </div>
        )}
        {/* Kategori listesi platform ve konu kodlarını birlikte taşır (akış tek kod kabul eder); liste tetikleyici kadar geniş
            açıldığı için en uzun ad ve kaydırma çubuğu sığacak genişlik verilir. */}
        <div className="min-w-52 flex-1 basis-52 sm:w-56 sm:flex-none">
          <Select
            aria-label={t("category")}
            value={filters.category}
            onChange={(value) => onChange({ ...filters, category: value, campaignStatus: value === "CAMPAIGN" ? filters.campaignStatus : "" })}
            options={categoryOptions}
          />
        </div>
        {filters.category === "CAMPAIGN" ? (
          <div className="min-w-40 flex-1 basis-40 sm:flex-none">
            <Select
              aria-label={t("campaign.label")}
              value={filters.campaignStatus}
              onChange={(value) => onChange({ ...filters, campaignStatus: value as FeedFilters["campaignStatus"] })}
              options={campaignOptions}
            />
          </div>
        ) : null}
        <GamePicker
          className="min-w-48 flex-1 basis-48 sm:max-w-64"
          label={t("game")}
          showLabel={false}
          value={filters.gameId}
          onChange={(gameId) => onChange({ ...filters, gameId })}
        />
        <div className="min-w-36 flex-1 basis-36 sm:flex-none">
          <Select aria-label={t("period.label")} value={filters.period} onChange={(value) => onChange({ ...filters, period: value as DatePeriod })} options={periodOptions} />
        </div>
      </form>
      {filters.eventId || hasActiveFilters(filters) ? (
        <div className="flex flex-wrap items-center gap-2">
          {filters.eventId ? (
            <span className="inline-flex items-center gap-1.5 rounded-control border border-primary/60 bg-primary/10 py-0.5 ps-2 text-xs font-semibold text-brand-text">
              <Icon name="calendar" className="size-3.5" />
              {t("eventFilter")}
              <button type="button" className={cn(buttonClass("ghost", "sm"), "h-7 px-2")} onClick={() => onChange({ ...filters, eventId: "" })} aria-label={t("clearEvent")}>
                <Icon name="close" className="size-3.5" />
              </button>
            </span>
          ) : null}
          <button type="button" className={buttonClass("ghost", "sm")} onClick={() => onChange({ ...EMPTY_FILTERS })}>
            <Icon name="close" className="size-4" />
            {t("clear")}
          </button>
        </div>
      ) : null}
    </div>
  );
}
