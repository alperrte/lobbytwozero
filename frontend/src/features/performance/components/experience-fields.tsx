"use client";

import { useEffect, useId, useState } from "react";
import { useTranslations } from "next-intl";
import { Select } from "@/shared/components/ui/select";
import { SearchField } from "@/shared/components/ui/search-field";
import { performanceApi } from "../services/performance-api";
import { graphicsPresets, type ExperienceHardware, type GameChoice, type GraphicsPreset } from "../types/performance";
import { control } from "./performance-ui";

export const RESOLUTION_PATTERN = /^\d{3,5}x\d{3,5}$/;
export const COMMON_RESOLUTIONS = ["1280x720", "1920x1080", "2560x1440", "3440x1440", "3840x2160"] as const;
export const inputClass = "min-h-10 w-full rounded-xl border border-control-border bg-surface-elevated px-3 py-2 text-sm text-text-primary placeholder:text-text-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

function usePresetOptions(allLabel?: string) {
  const t = useTranslations("Performance.experiences");
  const options = graphicsPresets.map((value) => ({ value, label: t(`preset.${value}`) }));
  return allLabel ? [{ value: "", label: allLabel }, ...options] : options;
}

/** Catalog game search; the selection carries only the game id and title. */
export function GameSearchField({ label, value, onChange }: { label: string; value: GameChoice | null; onChange: (game: GameChoice | null) => void }) {
  const t = useTranslations("Performance.experiences");
  const id = useId();
  const [query, setQuery] = useState("");
  const [result, setResult] = useState<{ q: string; items: GameChoice[]; failed: boolean }>();
  const trimmed = query.trim();
  useEffect(() => {
    if (!trimmed) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      performanceApi.searchGames(trimmed, controller.signal).then(
        (items) => setResult({ q: trimmed, items, failed: false }),
        () => { if (!controller.signal.aborted) setResult({ q: trimmed, items: [], failed: true }); }
      );
    }, 300);
    return () => { clearTimeout(timer); controller.abort(); };
  }, [trimmed]);
  const shown = result && result.q === trimmed ? result : undefined;
  if (value) {
    return <div>
      <span className="mb-1.5 block text-sm font-medium text-text-primary">{label}</span>
      <div className="flex min-h-10 items-center justify-between gap-3 rounded-xl border border-control-border bg-surface-elevated px-3 py-1.5">
        <span className="truncate text-sm font-medium" data-testid="selected-game">{value.title}</span>
        <button type="button" className="shrink-0 text-sm font-semibold text-brand-text hover:underline" onClick={() => onChange(null)}>{t("changeGame")}</button>
      </div>
    </div>;
  }
  return <div>
    <SearchField id={id} label={label} showLabel value={query} placeholder={t("gamePlaceholder")} onChange={(event) => setQuery(event.target.value)} />
    {trimmed ? <div className="mt-2 rounded-xl border border-border bg-surface" role="group" aria-label={t("gameResults")}>
      {!shown ? <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("searching")}</p>
        : shown.failed ? <p role="alert" className="px-3 py-2.5 text-sm text-text-secondary">{t("gameSearchFailed")}</p>
        : shown.items.length === 0 ? <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("noGames")}</p>
        : <ul>{shown.items.map((game) => <li key={game.gameId} className="border-b border-border last:border-b-0">
          <button type="button" className={`${control} w-full justify-start rounded-none border-0 bg-transparent`} onClick={() => { onChange(game); setQuery(""); }}>{game.title}</button>
        </li>)}</ul>}
    </div> : null}
  </div>;
}

export function ResolutionSelect({ value, onChange, allLabel, label, id }: { value: string; onChange: (value: string) => void; allLabel: string; label: string; id: string }) {
  return <div>
    <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-text-primary">{label}</label>
    <Select id={id} value={value} onChange={onChange} options={[{ value: "", label: allLabel }, ...COMMON_RESOLUTIONS.map((item) => ({ value: item, label: item }))]} />
  </div>;
}

export function PresetSelect({ value, onChange, allLabel, label, id }: { value: string; onChange: (value: GraphicsPreset | "") => void; allLabel?: string; label: string; id: string }) {
  const options = usePresetOptions(allLabel);
  return <div>
    <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-text-primary">{label}</label>
    <Select id={id} value={value} onChange={(next) => onChange(next as GraphicsPreset | "")} options={options} />
  </div>;
}

export function HardwareSummary({ hardware }: { hardware: ExperienceHardware }) {
  const t = useTranslations("Performance.experiences");
  const rows: Array<[string, string | null]> = [[t("cpu"), hardware.cpuName], [t("gpu"), hardware.gpuName], [t("ram"), hardware.ramGb === null ? null : `${hardware.ramGb} GB`]];
  return <dl className="grid gap-x-6 gap-y-1 text-sm sm:grid-cols-3">
    {rows.map(([name, value]) => <div key={name}><dt className="text-text-secondary">{name}</dt><dd className="font-medium">{value ?? t("notSpecified")}</dd></div>)}
  </dl>;
}
