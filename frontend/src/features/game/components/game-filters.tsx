"use client";

import { useId, useMemo, useState, type FormEvent } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { useAdultVerified } from "../hooks/use-adult-verified";
import { activeFilters, filterChipKeys, validateFilters } from "../services/discovery-query";
import { controlClass } from "./game-status";
import { ovalControlClass, ovalControlSize } from "@/shared/components/ui/styles";
import { GameCombobox } from "./game-combobox";
import { GameDatePicker } from "./game-date-picker";
import { termLabel } from "../services/format";
import { defaultCurrencyForLocale, marketForCurrency, marketLabel, marketOptions } from "../services/price-markets";
import { languageOptions } from "../services/language-options";
import { useGameResource } from "../hooks/use-game-resource";
import type { TermList } from "../types/game";
import { checkboxClass, primaryButtonClass } from "./game-ui";
import { Select } from "@/shared/components/ui/select";

const textKeys = ["genre", "platform", "language"] as const;
const resetKeys = [...filterChipKeys, "country", "currency", "page"];

type Draft = Record<string, string>;
function draftFrom(params: URLSearchParams, fallbackCurrency: string): Draft {
  return Object.fromEntries([...filterChipKeys, "currency"].map((key) => [key, params.get(key) ?? (key === "currency" ? fallbackCurrency : "")]));
}

/**
 * Tür/platform alanı: seçenekler yalnız public katalogdaki gerçek terimlerden gelir (GET /api/v1/game/terms). Uç boş, yüklenmemiş
 * veya hatalıysa seçenek uydurulmaz; alan serbest metin girişi olarak çalışır (filtre kodu elle yazılabilir).
 */
function TermCombobox({ id, termKind, value, onValueChange, placeholder }: { id: string; termKind: "GENRE" | "PLATFORM"; value: string; onValueChange: (value: string) => void; placeholder: string }) {
  const locale = useLocale();
  const result = useGameResource<TermList>({ kind: "terms", termKind }, { refreshOnFocus: false });
  const options = useMemo(() => (result.data?.items ?? []).map((item) => ({ value: item.code, label: termLabel(item, locale) })), [result.data, locale]);
  return <GameCombobox id={id} value={value} onValueChange={onValueChange} options={options} placeholder={placeholder} />;
}

/** Filtre paneli açma düğmesi (oval, ortak kontrol yüksekliği). Katalog araç çubuğunda sağda durur; panel `GameFilters` içindedir. */
export function GameFiltersButton({ params, open, onToggle, panelId }: { params: URLSearchParams; open: boolean; onToggle: () => void; panelId: string }) {
  const t = useTranslations("Game");
  const count = activeFilters(params).length;
  return <button type="button" aria-expanded={open} aria-controls={panelId} onClick={onToggle} className="inline-flex h-10 items-center justify-center gap-1.5 rounded-xl border border-transparent bg-surface-elevated px-3.5 text-sm font-medium text-text-primary transition-colors hover:border-control-border focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary aria-expanded:border-primary aria-expanded:text-brand-text">
    <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="square" strokeLinejoin="miter" aria-hidden="true" focusable="false"><path d="M2 3h20l-8 9v8l-4 2V12L2 3Z" /></svg>
    {t("filters")}{count > 0 && <span className="inline-flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-primary px-[5px] text-[10px] font-bold text-primary-foreground">{count}</span>}
  </button>;
}

export const gameFiltersPanelId = "game-filters-panel";

/** Filtre paneli: değerler yerel taslakta tutulur, "Uygula" ile tek seferde URL'ye yazılır (tuş başına istek yok). Açık/kapalı durumu katalog tutar. */
export function GameFilters({ params, onApply, open }: { params: URLSearchParams; onApply: (changes: Record<string, string>) => void; open: boolean }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const languages = useMemo(() => languageOptions(locale), [locale]);
  const id = useId();
  const adultVerified = useAdultVerified();
  const fallbackCurrency = defaultCurrencyForLocale(locale);
  const [draft, setDraft] = useState<Draft>(() => draftFrom(params, fallbackCurrency));
  const [source, setSource] = useState(params.toString());
  if (source !== params.toString()) { setSource(params.toString()); setDraft(draftFrom(params, fallbackCurrency)); }
  const errors = validateFilters(new URLSearchParams(draft));
  const set = (key: string, value: string) => setDraft((previous) => ({ ...previous, [key]: value }));
  function submit(event: FormEvent) {
    event.preventDefault();
    if (errors.length) return;
    // Ülke ve para birimi birlikte seçilir (USD→US, EUR→DE, TRY→TR ...); dilin varsayılan pazarı seçiliyse URL'ye yazılmaz (varsayılan zaten odur).
    const chosenDefault = marketForCurrency(draft.currency).currency === fallbackCurrency;
    onApply({ ...Object.fromEntries(Object.entries(draft).map(([key, value]) => [key, value.trim()])), country: chosenDefault ? "" : marketForCurrency(draft.currency).country, currency: chosenDefault ? "" : marketForCurrency(draft.currency).currency, page: "" });
  }
  return <div>
    {open && <form id={gameFiltersPanelId} onSubmit={submit} aria-label={t("filters")} className="mt-4 rounded-panel border border-border bg-surface p-5">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {textKeys.map((key) => key === "language"
          ? <div key={key} className="flex min-w-0 flex-col gap-2 text-sm"><label htmlFor={`${id}-language`}>{t(`fields.${key}`)}</label>
            <GameCombobox id={`${id}-language`} value={draft.language} onValueChange={(next) => set("language", next)} options={languages} placeholder={t("languagePlaceholder")} /></div>
          : <div key={key} className="flex min-w-0 flex-col gap-2 text-sm"><label htmlFor={`${id}-${key}`}>{t(`fields.${key}`)}</label>
            <TermCombobox id={`${id}-${key}`} termKind={key === "genre" ? "GENRE" : "PLATFORM"} value={draft[key]} onValueChange={(next) => set(key, next)} placeholder={t(key === "genre" ? "genrePlaceholder" : "platformPlaceholder")} /></div>)}
        <div className="flex min-w-0 flex-col gap-2 text-sm"><label htmlFor={`${id}-earlyAccess`}>{t("fields.earlyAccess")}</label>
          <Select id={`${id}-earlyAccess`} value={draft.earlyAccess} onChange={(value) => set("earlyAccess", value)} options={[{ value: "", label: t("all") }, { value: "true", label: t("yes") }, { value: "false", label: t("no") }]} /></div>
        <div className="flex flex-col gap-2 text-sm"><label htmlFor={`${id}-releasedAfter`}>{t("fields.releasedAfter")}</label><GameDatePicker oval id={`${id}-releasedAfter`} value={draft.releasedAfter} onValueChange={(next) => set("releasedAfter", next)} min="0001-01-01" max="9999-12-31" invalid={errors.includes("dateRange")} describedBy={errors.includes("dateRange") ? `${id}-date` : undefined} /></div>
        <div className="flex flex-col gap-2 text-sm"><label htmlFor={`${id}-releasedBefore`}>{t("fields.releasedBefore")}</label><GameDatePicker oval id={`${id}-releasedBefore`} value={draft.releasedBefore} onValueChange={(next) => set("releasedBefore", next)} min="0001-01-01" max="9999-12-31" invalid={errors.includes("dateRange")} describedBy={errors.includes("dateRange") ? `${id}-date` : undefined} /></div>
        <label className="flex flex-col gap-2 text-sm">{t("fields.minRating")}<input type="number" inputMode="decimal" min={1} max={10} step="0.01" value={draft.minRating} onChange={(event) => set("minRating", event.target.value)} className={`${ovalControlClass} ${ovalControlSize.md}`} aria-invalid={errors.includes("minRating") || undefined} aria-describedby={errors.includes("minRating") ? `${id}-rating` : undefined} /></label>
        <div className="flex min-w-0 flex-col gap-2 text-sm"><label htmlFor={`${id}-currency`}>{t("fields.country")}</label><Select id={`${id}-currency`} value={marketForCurrency(draft.currency).currency} onChange={(value) => set("currency", value)} options={marketOptions(locale).map((market) => ({ value: market.currency, label: marketLabel(market, locale) }))} /></div>
        {["popularOnly", "discountedOnly", "includeAdult"].map((key) => key === "includeAdult" && !adultVerified
          ? <p key={key} className="self-end text-sm text-text-secondary">{t("adultVerifyHint")} <Link href="/profile/settings" className="inline-flex min-h-11 items-center text-brand-text underline-offset-4 hover:underline">{t("adultVerifyLink")}</Link></p>
          : <label key={key} className="flex min-h-11 items-center gap-3 self-end text-sm"><input type="checkbox" className={checkboxClass} checked={draft[key] === "true"} onChange={(event) => set(key, event.target.checked ? "true" : "")} />{t(`fields.${key}`)}</label>)}
      </div>
      {errors.includes("dateRange") && <p id={`${id}-date`} role="alert" className="mt-4 text-sm text-brand-text">{t("filterErrors.dateRange")}</p>}
      {errors.includes("minRating") && <p id={`${id}-rating`} role="alert" className="mt-4 text-sm text-brand-text">{t("filterErrors.minRating")}</p>}
      <p className="mt-4 text-sm text-text-secondary">{t("filterHelp")}</p>
      <div className="mt-4 flex flex-wrap gap-3">
        <button type="submit" className={primaryButtonClass} disabled={errors.length > 0}>{t("applyFilters")}</button>
        <button type="button" className={controlClass} onClick={() => onApply(Object.fromEntries(resetKeys.map((key) => [key, ""])))}>{t("clearFilters")}</button>
      </div>
    </form>}
  </div>;
}

/** Aktif filtreler: her biri tek tek kaldırılabilir; hepsi birlikte temizlenebilir. */
export function GameActiveFilters({ params, onChange }: { params: URLSearchParams; onChange: (changes: Record<string, string>) => void }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const chips = [
    ...activeFilters(params).map(({ key, value }) => ({ key, text: key === "popularOnly" || key === "discountedOnly" || key === "includeAdult" ? t(`fields.${key}`) : `${t(`fields.${key}`)}: ${key === "earlyAccess" ? t(value === "true" ? "yes" : "no") : value}` })),
    ...(params.get("currency") && marketForCurrency(params.get("currency")).currency !== defaultCurrencyForLocale(locale) ? [{ key: "currency", text: `${t("fields.country")}: ${marketLabel(marketForCurrency(params.get("currency")), locale)}` }] : [])
  ];
  if (!chips.length) return null;
  return <div className="flex flex-wrap items-center gap-2" role="group" aria-label={t("activeFilters")}>
    {chips.map((chip) => <button key={chip.key} type="button" onClick={() => onChange({ [chip.key]: "", page: "" })} aria-label={t("removeFilter", { filter: chip.text })}
      className="inline-flex min-h-9 items-center gap-2 rounded-full border border-control-border bg-surface px-3 text-sm hover:border-primary hover:text-brand-text">
      <span className="[overflow-wrap:anywhere]">{chip.text}</span><Icon name="close" width={14} height={14} /></button>)}
    <button type="button" className="min-h-9 px-2 text-sm text-brand-text underline-offset-4 hover:underline" onClick={() => onChange(Object.fromEntries(resetKeys.map((key) => [key, ""])))}>{t("clearFilters")}</button>
  </div>;
}
