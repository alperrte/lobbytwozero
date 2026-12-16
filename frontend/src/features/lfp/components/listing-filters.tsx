"use client";

import { useEffect, useId, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { DatePicker } from "@/shared/components/ui/date-picker";
import { Select } from "@/shared/components/ui/select";
import { ovalControlClass, ovalControlSize } from "@/shared/components/ui/styles";
import { cn } from "@/shared/utils/cn";
import { isoToLocal, LIMITS } from "../schemas/listing-form";
import { PLATFORMS, WHEN_PRESETS, type ListingFilters, type Platform } from "../types/lfp.types";
import { GameCombobox } from "./game-combobox";
import { usePlatformLabel } from "./listing-parts";

type ListingFiltersProps = {
  /** Metin araması; ızgaranın ilk hücresidir. */
  search: ReactNode;
  /** Saat, mikrofon, seviye ve rol de gösterilsin mi. */
  more: boolean;
  filters: ListingFilters;
  /** Seçili oyunun adı (adres çubuğunda yalnız kimlik tutulur). */
  gameTitle: string | null;
  onChange: (next: ListingFilters, gameTitle?: string | null) => void;
};

const ANY = "";
const HOURS = Array.from({ length: 24 }, (_, hour) => hour);
const hourLabel = (hour: number) => `${String(hour).padStart(2, "0")}:00`;
const DEBOUNCE_MS = 400;

/** Metin süzgeci: yazdıkça değil, kısa bir duraksamadan sonra uygulanır (web-rules §7.1 debounce). */
function TextFilter({ label, value, max, placeholder, onCommit }: Readonly<{ label: string; value: string; max: number; placeholder: string; onCommit: (value: string) => void }>) {
  const id = useId();
  const [draft, setDraft] = useState(value);
  const [shownFor, setShownFor] = useState(value);
  if (shownFor !== value) {
    setShownFor(value);
    setDraft(value);
  }
  useEffect(() => {
    if (draft.trim() === value) return;
    const timer = setTimeout(() => onCommit(draft.trim()), DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [draft, value, onCommit]);
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium text-text-primary">
        {label}
      </label>
      <input
        id={id}
        value={draft}
        maxLength={max}
        placeholder={placeholder}
        onChange={(event) => setDraft(event.target.value)}
        className={cn(ovalControlClass, ovalControlSize.md, "placeholder:text-text-secondary")}
      />
    </div>
  );
}

/** Saat sınırı. Diğer sınırla aynı saat seçilemez. */
function HourSelect({ label, value, other, onCommit }: Readonly<{ label: string; value?: number; other?: number; onCommit: (value?: number) => void }>) {
  const t = useTranslations("Lfp.filters");
  const id = useId();
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium">{label}</label>
      <Select
        id={id}
        value={value === undefined ? ANY : String(value)}
        onChange={(next) => onCommit(next === ANY ? undefined : Number(next))}
        options={[{ value: ANY, label: t("hourAny") }, ...HOURS.filter((hour) => hour !== other).map((hour) => ({ value: String(hour), label: hourLabel(hour) }))]}
      />
    </div>
  );
}

const PICK_DAY = "date";

/** Oyun zamanı: hazır aralıklar ya da takvimden bir gün. Takvim temizlenince listeye dönülür. */
function WhenFilter({ value, onCommit }: Readonly<{ value?: string; onCommit: (value?: string) => void }>) {
  const t = useTranslations("Lfp.filters");
  const picker = useTranslations("Lfp.form.picker");
  const id = useId();
  const [picking, setPicking] = useState(false);
  const isPreset = (WHEN_PRESETS as readonly string[]).includes(value ?? "");
  const calendar = picking || (value !== undefined && !isPreset);
  const [today] = useState(() => isoToLocal(new Date().toISOString()).slice(0, 10));
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium">{t("when")}</label>
      {calendar ? (
        <DatePicker
          id={id}
          value={picking ? "" : value}
          min={today}
          className="min-h-10! rounded-xl border-transparent! bg-surface-elevated"
          onValueChange={(day) => {
            setPicking(false);
            onCommit(day || undefined);
          }}
          labels={{
            placeholder: picker("placeholder"), open: picker("open", { field: t("when") }), dialog: picker("dialog"), today: picker("today"),
            clear: picker("clear"), prevMonth: picker("prevMonth"), nextMonth: picker("nextMonth"), month: picker("month"), year: picker("year"),
            invalid: picker.raw("invalid") as string
          }}
        />
      ) : (
        <Select
          id={id}
          value={value ?? ANY}
          onChange={(next) => {
            if (next === PICK_DAY) setPicking(true);
            else onCommit(next || undefined);
          }}
          options={[
            { value: ANY, label: t("anyTime") },
            ...WHEN_PRESETS.map((preset) => ({ value: preset as string, label: t(`whenOptions.${preset}`) })),
            { value: PICK_DAY, label: t("pickDay") }
          ]}
        />
      )}
    </div>
  );
}

/**
 * Filtre alanları (LFP-11), sonuçların üstünde yatay ızgara: oyun, platform, oyun zamanı; `more` açıkken saat aralığı, mikrofon, seviye ve rol. Süzgeçler birlikte (VE) uygulanır ve adres
 * çubuğunda tutulur. Seviye süzgecinde seviyesi belirtilmemiş ilanlar da eşleşir (her seviyeye açık ilan).
 */
export function ListingFiltersPanel({ search, more, filters, gameTitle, onChange }: ListingFiltersProps) {
  const t = useTranslations("Lfp.filters");
  const platform = usePlatformLabel();
  const gameLabel = useId();
  const ids = { platform: useId(), mic: useId() };
  const set = (patch: Partial<ListingFilters>) => onChange({ ...filters, ...patch });

  return (
    <div className="grid items-end gap-3 sm:grid-cols-2 lg:grid-cols-4 xl:grid-cols-5">
      {search}
      <div className="flex min-w-0 flex-col gap-1.5">
        <span id={gameLabel} className="text-sm font-medium text-text-primary">{t("game")}</span>
        {filters.gameId ? (
          <div className="flex items-center gap-2 rounded-xl bg-surface-elevated px-3.5 py-2">
            <Icon name="gamepad" className="size-4 shrink-0 text-text-secondary" />
            <span className="min-w-0 flex-1 truncate text-sm">{gameTitle ?? t("selectedGame")}</span>
            <button
              type="button"
              onClick={() => onChange({ ...filters, gameId: undefined }, null)}
              aria-label={t("clearGame")}
              className="inline-flex size-7 items-center justify-center rounded-full text-text-secondary hover:bg-surface hover:text-text-primary focus-visible:outline-2 focus-visible:outline-focus"
            >
              <Icon name="close" className="size-4" />
            </button>
          </div>
        ) : (
          <GameCombobox labelledBy={gameLabel} placeholder={t("allGames")} onPick={(game) => onChange({ ...filters, gameId: game.gameId }, game.title)} />
        )}
      </div>

      <WhenFilter value={filters.when} onCommit={(when) => set({ when })} />

      <div className="flex flex-col gap-1.5">
        <label htmlFor={ids.platform} className="text-sm font-medium">{t("platform")}</label>
        <Select
          id={ids.platform}
          value={filters.platform ?? ANY}
          onChange={(value) => set({ platform: value ? (value as Platform) : undefined })}
          options={[{ value: ANY, label: t("all") }, ...PLATFORMS.map((value) => ({ value, label: platform(value) }))]}
        />
      </div>

      {more ? (
        <>
          <HourSelect label={t("hourFrom")} value={filters.hourFrom} other={filters.hourTo} onCommit={(hourFrom) => set({ hourFrom })} />
          <HourSelect label={t("hourTo")} value={filters.hourTo} other={filters.hourFrom} onCommit={(hourTo) => set({ hourTo })} />

          <div className="flex flex-col gap-1.5">
            <label htmlFor={ids.mic} className="text-sm font-medium">{t("mic")}</label>
            <Select
              id={ids.mic}
              value={filters.micRequired === undefined ? ANY : filters.micRequired ? "required" : "optional"}
              onChange={(value) => set({ micRequired: value === ANY ? undefined : value === "required" })}
              options={[
                { value: ANY, label: t("micAny") },
                { value: "required", label: t("micRequired") },
                { value: "optional", label: t("micOptional") }
              ]}
            />
          </div>

          <TextFilter label={t("skill")} value={filters.skillLevel ?? ""} max={LIMITS.skillLevel} placeholder={t("skillPlaceholder")} onCommit={(value) => set({ skillLevel: value || undefined })} />
          <TextFilter label={t("role")} value={filters.role ?? ""} max={LIMITS.role} placeholder={t("rolePlaceholder")} onCommit={(value) => set({ role: value || undefined })} />
        </>
      ) : null}
    </div>
  );
}
