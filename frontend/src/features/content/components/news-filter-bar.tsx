"use client";

import { useEffect, useId, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { MultiSelect } from "@/shared/components/ui/multi-select";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { cn } from "@/shared/utils/cn";
import { categoryLabel } from "../hooks/use-card-context";
import { useGames } from "../hooks/use-directory";
import { LIMITS, searchIssue } from "../schemas/content.schema";
import { EMPTY_FILTERS, MAX_FILTER_CATEGORIES } from "../services/content-query";
import { CATEGORY_KINDS, type Category, type DatePeriod, type FeedFilters } from "../types/content.types";

/** Arama kutusundan sonra filtrelerin uygulanması için bekleme (her tuşta istek atılmaz). */
export const SEARCH_DEBOUNCE_MS = 400;

// Etkin süzgeç etiketi (oval) ve içindeki kaldırma düğmesi.
const chipClass =
  "inline-flex min-h-8 max-w-full items-center gap-1 rounded-full border border-border bg-surface-elevated py-0.5 ps-3 pe-1 text-xs font-semibold text-text-primary";
const chipButtonClass =
  "inline-flex size-6 shrink-0 items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-focus";

/**
 * Haber akışı süzgeçleri: TEK arama kutusu (haber başlığı/özeti/gövdesi ve oyun adı; ayrı "Oyun Ara" alanı yok), çoklu
 * kategori seçimi (platform, konu ve oyun türü grupları; herhangi biri eşleşir) ve dönem ("Tüm Zamanlar" varsayılan).
 * Hepsi birlikte uygulanır. Arama 400 ms gecikmeyle ve yalnız geçerli metinle (2–100 karakter) uygulanır; seçimler anında
 * uygulanır. Etkin her süzgeç altta kaldırılabilir etiket olarak görünür.
 */
export function NewsFilterBar({
  filters,
  categories,
  onChange
}: {
  filters: FeedFilters;
  categories: readonly Category[];
  onChange: (next: FeedFilters) => void;
}) {
  const t = useTranslations("Content.filters");
  const locale = useLocale();
  const hintId = useId();
  // `draft` kutuda yazılan metindir; `applied` en son URL'den gelen arama metnini hatırlar (dış değişimi ayırt etmek için).
  const [draft, setDraft] = useState(filters.q);
  const [applied, setApplied] = useState(filters.q);
  // URL dışarıdan değişirse (geri/ileri, etiket kaldırma, temizle) arama kutusu da eşitlenir.
  if (applied !== filters.q) {
    setApplied(filters.q);
    setDraft(filters.q);
  }
  const issue = searchIssue(draft);

  // Arama gecikmeli uygulanır: her tuşta istek atılmaz, geçersiz metin hiç uygulanmaz; yeni tuşta bekleyen zamanlayıcı iptal edilir.
  useEffect(() => {
    if (draft.trim() === filters.q.trim() || issue) return;
    const timer = setTimeout(() => onChange({ ...filters, q: draft.trim() }), SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [draft, filters, issue, onChange]);

  // Oyun süzgeci yalnız detaydaki bağlantıdan gelir; etikette oyunun adı için tek kart okunur.
  const games = useGames([filters.gameId || null]);
  const byCode = new Map(categories.map((category) => [category.code, category]));
  // Kategoriler gruplarıyla listelenir; sınıra ulaşınca seçili olmayanlar devre dışı kalır (sunucu da en çok 10 kabul eder).
  const categoryOptions = CATEGORY_KINDS.flatMap((kind) =>
    categories
      .filter((category) => category.kind === kind)
      .map((category) => ({
        value: category.code,
        label: categoryLabel(category, locale),
        group: t(`group.${kind}`),
        disabled: !filters.categories.includes(category.code) && filters.categories.length >= MAX_FILTER_CATEGORIES
      }))
  );
  const periodOptions: Array<{ value: DatePeriod; label: string }> = [
    { value: "", label: t("period.all") },
    { value: "day", label: t("period.day") },
    { value: "week", label: t("period.week") },
    { value: "month", label: t("period.month") },
    { value: "year", label: t("period.year") }
  ];
  const periodLabel = periodOptions.find((option) => option.value === filters.period)?.label ?? "";
  const game = filters.gameId ? games(filters.gameId) : null;

  // Etkin her süzgeç kaldırılabilir etiket olur; `remove` yalnız o süzgeci temizler.
  const chips: Array<{ key: string; label: string; remove: () => void }> = [];
  if (filters.q) chips.push({ key: "q", label: t("chip.search", { q: filters.q }), remove: () => onChange({ ...filters, q: "" }) });
  for (const code of filters.categories) {
    const category = byCode.get(code);
    chips.push({
      key: `category-${code}`,
      label: category ? categoryLabel(category, locale) : code,
      remove: () => onChange({ ...filters, categories: filters.categories.filter((item) => item !== code) })
    });
  }
  if (filters.period) chips.push({ key: "period", label: periodLabel, remove: () => onChange({ ...filters, period: "" }) });
  if (filters.gameId) {
    chips.push({
      key: "game",
      label: t("chip.game", { game: game?.state === "found" ? game.value.title : t("chip.gameUnknown") }),
      remove: () => onChange({ ...filters, gameId: "" })
    });
  }
  if (filters.eventId) chips.push({ key: "event", label: t("eventFilter"), remove: () => onChange({ ...filters, eventId: "" }) });

  return (
    <div className="mb-5 space-y-3">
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
        <div className="min-w-52 flex-1 basis-52 sm:w-60 sm:flex-none">
          <MultiSelect
            aria-label={t("category")}
            placeholder={t("allCategories")}
            options={categoryOptions}
            value={filters.categories}
            onChange={(value) => onChange({ ...filters, categories: value })}
          />
        </div>
        <div className="min-w-40 flex-1 basis-40 sm:flex-none">
          <Select aria-label={t("period.label")} value={filters.period} onChange={(value) => onChange({ ...filters, period: value as DatePeriod })} options={periodOptions} />
        </div>
      </form>
      {chips.length > 0 ? (
        <div className="flex flex-wrap items-center gap-2" aria-label={t("activeFilters")} role="group">
          {chips.map((chip) => (
            <span key={chip.key} className={chipClass}>
              <span className="truncate">{chip.label}</span>
              <button type="button" className={chipButtonClass} onClick={chip.remove} aria-label={t("removeFilter", { filter: chip.label })}>
                <Icon name="close" className="size-3.5" />
              </button>
            </span>
          ))}
          {/* "Temizle" yalnız birden çok etiket varken anlamlıdır; tek etiket kendi çarpısıyla kaldırılır. */}
          {chips.length > 1 ? (
            <button
              type="button"
              className={cn("inline-flex min-h-8 items-center gap-1 rounded-full px-3 text-xs font-semibold text-brand-text hover:underline", "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus")}
              onClick={() => onChange({ ...EMPTY_FILTERS })}
            >
              {t("clear")}
            </button>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
