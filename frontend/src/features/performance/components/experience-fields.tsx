"use client";

import { useEffect, useId, useRef, useState, type KeyboardEvent } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Select } from "@/shared/components/ui/select";
import { SearchField } from "@/shared/components/ui/search-field";
import { menuItemClass, ovalControlClass, ovalControlSize } from "@/shared/components/ui/styles";
import { cn } from "@/shared/utils/cn";
import { performanceApi } from "../services/performance-api";
import { graphicsPresets, type ExperienceHardware, type GameChoice, type GraphicsPreset } from "../types/performance";

export const RESOLUTION_PATTERN = /^\d{3,5}x\d{3,5}$/;
export const COMMON_RESOLUTIONS = ["1280x720", "1920x1080", "2560x1440", "3440x1440", "3840x2160"] as const;
/** Tek satırlık metin alanları: LTZ ovali, 40px (Select ve SearchField ile aynı yükseklik ve yarıçap). */
export const inputClass = cn(ovalControlClass, ovalControlSize.md, "placeholder:text-text-secondary aria-invalid:border-primary");
/** Çok satırlı not alanı: aynı yüzey ve kenarlık dili, ama hap değil (rounded-xl) ve yükseklik içeriğe göre. */
export const textareaClass = cn(ovalControlClass, "block min-h-20 resize-y px-3.5 py-2.5 text-sm leading-6 placeholder:text-text-secondary");

function usePresetOptions(allLabel?: string) {
  const t = useTranslations("Performance.experiences");
  const options = graphicsPresets.map((value) => ({ value, label: t(`preset.${value}`) }));
  return allLabel ? [{ value: "", label: allLabel }, ...options] : options;
}

/**
 * Katalog oyun araması: sonuçlar alanın altında açılan listede çıkar; seçim yalnız oyun kimliği ve adını taşır.
 * Klavye: aşağı ok listeye geçer, yukarı/aşağı seçenekler arasında gezer, ilk seçenekte yukarı ok alana döner.
 * Escape yalnız açık listeyi kapatır (üst bileşenlerin Escape davranışına, ör. filtre paneli, geçmez) ve odağı alana verir.
 * Seçili oyun açıkça gösterilir ve "Oyunu kaldır" düğmesiyle temizlenir. Seçilen seçenek DOM'dan kalktığı için odak
 * kaybolmasın diye seçimden sonra odak "Oyunu kaldır" düğmesine, kaldırınca arama alanına taşınır. Dışarıdan gelen
 * (ör. düzenleme formunun başlangıç) değeri odağı çalmaz. `showLabel` etiketi görünür yapar (form).
 */
export function GameSearchField({ label, value, onChange, showLabel = false, className }: { label: string; value: GameChoice | null; onChange: (game: GameChoice | null) => void; showLabel?: boolean; className?: string }) {
  const t = useTranslations("Performance.experiences");
  const id = useId();
  const root = useRef<HTMLDivElement>(null);
  const clearButton = useRef<HTMLButtonElement>(null);
  /** Yalnız bu alandaki seçim/kaldırma sonrası odak hedefi; değer değişince bir kez uygulanır. */
  const focusAfter = useRef<"clear" | "input" | null>(null);
  const [query, setQuery] = useState("");
  const [closedFor, setClosedFor] = useState<string | null>(null);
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
  const open = Boolean(trimmed) && closedFor !== trimmed;
  const options = () => Array.from(root.current?.querySelectorAll<HTMLButtonElement>("[data-game-option]") ?? []);
  const input = () => root.current?.querySelector<HTMLInputElement>("input");
  useEffect(() => {
    const target = focusAfter.current;
    focusAfter.current = null;
    if (target === "clear") clearButton.current?.focus();
    else if (target === "input") root.current?.querySelector<HTMLInputElement>("input")?.focus();
  }, [value]);

  function choose(game: GameChoice | null) {
    focusAfter.current = game ? "clear" : "input";
    onChange(game);
  }

  function onKeyDown(event: KeyboardEvent) {
    if (!open) return;
    if (event.key === "Escape") {
      event.preventDefault();
      setClosedFor(trimmed);
      input()?.focus();
      return;
    }
    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
    const items = options();
    if (items.length === 0) return;
    event.preventDefault();
    const current = items.indexOf(document.activeElement as HTMLButtonElement);
    if (event.key === "ArrowDown") items[Math.min(current + 1, items.length - 1)]?.focus();
    else if (current <= 0) input()?.focus();
    else items[current - 1]?.focus();
  }

  if (value) {
    return <div className={cn("min-w-0", className)}>
      <span className={showLabel ? "mb-1.5 block text-sm font-medium text-text-primary" : "sr-only"}>{label}</span>
      <div className="flex h-10 min-w-0 items-center justify-between gap-2 rounded-xl border border-control-border bg-surface-elevated ps-3.5 pe-1.5">
        <span className="truncate text-sm font-medium" data-testid="selected-game">{value.title}</span>
        <button ref={clearButton} type="button" aria-label={t("clearGame")} className="inline-flex size-7 shrink-0 items-center justify-center rounded-lg text-text-secondary hover:bg-surface hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus" onClick={() => choose(null)}>
          <Icon name="close" className="size-4" />
        </button>
      </div>
    </div>;
  }
  return <div ref={root} className={cn("relative min-w-0", className)} onKeyDown={onKeyDown}
    onBlur={(event) => { if (trimmed && !event.currentTarget.contains(event.relatedTarget)) setClosedFor(trimmed); }}>
    <SearchField id={id} label={label} showLabel={showLabel} value={query} placeholder={t("gamePlaceholder")}
      onFocus={(event) => { if (!root.current?.contains(event.relatedTarget)) setClosedFor(null); }} onChange={(event) => { setQuery(event.target.value); setClosedFor(null); }} />
    {open ? <div role="group" aria-label={t("gameResults")} onMouseDown={(event) => event.preventDefault()}
      className="absolute inset-x-0 top-full z-40 mt-2 max-h-72 overflow-y-auto rounded-xl border border-border bg-surface p-2 shadow-popover animate-pop-in sm:inset-x-auto sm:start-0 sm:w-80">
      {!shown ? <p role="status" className="px-3 py-2 text-sm text-text-secondary">{t("searching")}</p>
        : shown.failed ? <p role="alert" className="px-3 py-2 text-sm text-text-secondary">{t("gameSearchFailed")}</p>
        : shown.items.length === 0 ? <p role="status" className="px-3 py-2 text-sm text-text-secondary">{t("noGames")}</p>
        : <ul>{shown.items.map((game) => <li key={game.gameId}>
          <button type="button" data-game-option className={cn(menuItemClass, "break-words")} onClick={() => { choose(game); setQuery(""); }}>{game.title}</button>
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
