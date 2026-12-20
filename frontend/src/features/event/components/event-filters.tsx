"use client";

import { useEffect, useId, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { DatePicker } from "@/shared/components/ui/date-picker";
import { Icon } from "@/shared/components/ui/icons";
import { MultiSelect } from "@/shared/components/ui/multi-select";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { cn } from "@/shared/utils/cn";
import { useDateLabels } from "../hooks/use-date-labels";
import { DATE_PRESETS, EMPTY_FILTERS, hasActiveFilters, presetOf, presetRange } from "../services/event-query";
import { EVENT_PLATFORMS, EVENT_TYPES, SEARCH_MAX, type EventFilters, type EventPlatform, type EventType } from "../types/event.types";
import { GamePicker } from "./game-picker";
import { panel } from "./event-ui";

const FILTER_DELAY_MS = 400;

/** Araç çubuğu alanı: görünür etiket metni `aria-hidden`, erişilebilir ad kontrolün `aria-label`'ı (frontend-layout §3.3 b). */
function FilterField({ label, children, className }: { label: string; children: ReactNode; className?: string }) {
  return (
    <div className={cn("flex min-w-0 flex-col gap-1.5", className)}>
      <span aria-hidden="true" className="text-sm font-medium text-text-primary">{label}</span>
      {children}
    </div>
  );
}

/**
 * Liste ve takvim filtreleri (EVT-05/06). Listede tek arama alanı etkinlik adını ve bağlı oyunun adını birlikte arar (sunucu `q`:
 * başlıkta içerir, oyun adında baştan eşleşme; KD-5/B); ayrı oyun seçici yalnız takvimdedir. Sağda isteğe bağlı eylem
 * (Etkinlik oluştur). Değerler URL'de tutulur; arama 400 ms gecikmeyle uygulanır. Tarih hazır seçimleri (bugün, bu hafta, bu ay)
 * mevcut `from`/`to` gün aralığına çevrilir; "Özel aralık" iki tarih alanı açar. Takvimde arama ve tarih yoktur: sunucu takvimde
 * `q` kabul etmez, aralığı görünüm belirler. Sıralama seçeneği yoktur: sunucu sırası sabittir (başlangıç artan).
 */
export function EventFiltersBar({
  filters,
  onChange,
  mode = "list",
  action
}: {
  filters: EventFilters;
  onChange: (next: EventFilters) => void;
  mode?: "list" | "calendar";
  action?: ReactNode;
}) {
  const t = useTranslations("Event.filters");
  const tType = useTranslations("Event.type");
  const tPlatform = useTranslations("Event.platform");
  const labels = useDateLabels();
  const fromId = useId();
  const toId = useId();
  const [draft, setDraft] = useState(filters.q);
  const [applied, setApplied] = useState(filters.q);
  const [customOpen, setCustomOpen] = useState(false);
  if (applied !== filters.q) {
    setApplied(filters.q);
    setDraft(filters.q);
  }

  useEffect(() => {
    if (mode !== "list" || draft.trim() === filters.q.trim()) return;
    const timer = setTimeout(() => onChange({ ...filters, q: draft.trim() }), FILTER_DELAY_MS);
    return () => clearTimeout(timer);
  }, [draft, filters, mode, onChange]);

  const calendarFilters = { ...filters, q: "", from: "", to: "" };
  const active = hasActiveFilters(mode === "list" ? filters : calendarFilters);
  const preset = presetOf(filters.from, filters.to);
  const datePreset = preset === "" && customOpen ? "CUSTOM" : preset;
  const list = mode === "list";

  return (
    <form
      role="search"
      aria-label={t("label")}
      className={cn(panel, "mb-6 p-4 sm:p-5")}
      onSubmit={(event) => {
        event.preventDefault();
        if (list) onChange({ ...filters, q: draft.trim() });
      }}
    >
      <div className={cn("flex flex-wrap items-end gap-3", list && !!action && "xl:grid xl:grid-cols-[minmax(0,1.5fr)_repeat(3,minmax(0,1fr))_auto]")}>
        {list ? (
          <SearchField
            className="min-w-0 flex-[1.4_1_15rem] xl:min-w-0"
            label={t("search")}
            showLabel
            value={draft}
            maxLength={SEARCH_MAX}
            placeholder={t("searchPlaceholder")}
            onChange={(event) => setDraft(event.target.value)}
          />
        ) : null}
        {list ? null : (
          <GamePicker className="min-w-44 flex-1 basis-44 xl:min-w-0" label={t("game")} value={filters.gameId} onChange={(gameId) => onChange({ ...filters, gameId })} />
        )}
        <FilterField label={t("type")} className="min-w-40 flex-1 basis-40 xl:min-w-0">
          <MultiSelect
            aria-label={t("type")}
            placeholder={t("allTypes")}
            value={filters.types}
            onChange={(types) => onChange({ ...filters, types: types as EventType[] })}
            options={EVENT_TYPES.map((type) => ({ value: type, label: tType(type) }))}
          />
        </FilterField>
        {list ? (
          <FilterField label={t("date")} className="min-w-40 flex-1 basis-40 xl:min-w-0">
            <Select
              aria-label={t("date")}
              value={datePreset || "ALL"}
              // "Tüm tarihler" bir seçim değil varsayılandır: diğer filtrelerin boş durumu gibi ikincil metin rengiyle görünür.
              className={datePreset ? undefined : "text-text-secondary"}
              onChange={(value) => {
                if (value === "CUSTOM") {
                  setCustomOpen(true);
                  return;
                }
                setCustomOpen(false);
                const next = (DATE_PRESETS as readonly string[]).includes(value) ? presetRange(value as (typeof DATE_PRESETS)[number]) : { from: "", to: "" };
                onChange({ ...filters, ...next });
              }}
              options={[
                { value: "ALL", label: t("preset.ALL") },
                ...DATE_PRESETS.map((value) => ({ value, label: t(`preset.${value}`) })),
                { value: "CUSTOM", label: t("preset.CUSTOM") }
              ]}
            />
          </FilterField>
        ) : null}
        <FilterField label={t("platform")} className="min-w-40 flex-1 basis-40 xl:min-w-0">
          <MultiSelect
            aria-label={t("platform")}
            placeholder={t("allPlatforms")}
            value={filters.platforms}
            onChange={(platforms) => onChange({ ...filters, platforms: platforms as EventPlatform[] })}
            options={EVENT_PLATFORMS.map((platform) => ({ value: platform, label: tPlatform(platform) }))}
          />
        </FilterField>
        {action ? <div className="flex shrink-0 items-end max-sm:w-full max-sm:[&>*]:w-full">{action}</div> : null}
      </div>

      {list && datePreset === "CUSTOM" ? (
        <fieldset className="mt-3 flex flex-wrap items-end gap-3 border-t border-border pt-3">
          <legend className="sr-only">{t("dateRange")}</legend>
          <div className="min-w-40 flex-1 basis-40 sm:max-w-60">
            <label htmlFor={fromId} className="mb-1.5 block text-sm font-medium text-text-primary">{t("from")}</label>
            <DatePicker
              labels={labels}
              id={fromId}
              value={filters.from}
              max={filters.to || undefined}
              onValueChange={(from) => onChange({ ...filters, from, to: filters.to && from && filters.to < from ? "" : filters.to })}
              className="rounded-xl bg-surface-elevated"
            />
          </div>
          <div className="min-w-40 flex-1 basis-40 sm:max-w-60">
            <label htmlFor={toId} className="mb-1.5 block text-sm font-medium text-text-primary">{t("to")}</label>
            <DatePicker labels={labels} id={toId} value={filters.to} min={filters.from || undefined} onValueChange={(to) => onChange({ ...filters, to })} className="rounded-xl bg-surface-elevated" />
          </div>
        </fieldset>
      ) : null}

      {active ? (
        <div className="mt-3 flex justify-end">
          <button
            type="button"
            className={buttonClass("ghost", "sm")}
            onClick={() => {
              setCustomOpen(false);
              onChange(EMPTY_FILTERS);
            }}
          >
            <Icon name="close" className="size-4" />
            {t("clear")}
          </button>
        </div>
      ) : null}
    </form>
  );
}
