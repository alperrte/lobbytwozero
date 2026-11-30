"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { Checkbox } from "@/shared/components/ui/checkbox";
import { Select } from "@/shared/components/ui/select";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { GameChoice, GraphicsPreset, SharedExperience } from "../types/performance";
import { GameSearchField, PresetSelect, ResolutionSelect } from "./experience-fields";
import { control, PerformanceError } from "./performance-ui";
import type { Computer } from "./use-computers";

function hardwareLine(item: SharedExperience, unknown: string) {
  const { cpuName, gpuName, ramGb } = item.hardware;
  return [gpuName, cpuName, ramGb === null ? null : `${ramGb} GB`].map((value) => value ?? unknown).join(" · ");
}

export function ExperienceCard({ item }: { item: SharedExperience }) {
  const t = useTranslations("Performance.experiences");
  return <article className="flex min-w-0 flex-col gap-3 rounded-panel border border-border bg-surface p-4" data-testid="experience-card">
    <header className="flex items-start justify-between gap-2">
      <h3 className="min-w-0 break-words font-display text-lg font-semibold leading-snug">{item.gameTitle}</h3>
      <p className="shrink-0 font-display text-2xl font-semibold leading-none">{item.avgFps}{" "}<span className="text-xs font-medium text-text-secondary">FPS</span></p>
    </header>
    <ul className="flex flex-wrap gap-2 text-xs font-medium" aria-label={t("settings")}>
      <li className="rounded-full border border-border bg-surface-elevated px-2.5 py-0.5">{item.resolution}</li>
      <li className="rounded-full border border-border bg-surface-elevated px-2.5 py-0.5">{t(`preset.${item.graphicsPreset}`)}</li>
      {item.matchReasons.length > 0
        ? <li className="rounded-full border border-primary px-2.5 py-0.5 text-brand-text">{t(`match.${[...item.matchReasons].sort().join("_")}`)}</li>
        : null}
    </ul>
    <p className="break-words text-sm text-text-secondary">{hardwareLine(item, t("notSpecified"))}</p>
    {item.note ? <p className="whitespace-pre-wrap break-words text-sm">{item.note}</p> : null}
    <p className="mt-auto text-xs text-text-secondary">{t("declared")}{item.mine ? ` · ${t("mine")}` : ""}</p>
  </article>;
}

function CardSkeleton() {
  return <div className="h-40 animate-pulse rounded-panel border border-border bg-surface-elevated motion-reduce:animate-none" aria-hidden="true" />;
}

type FeedProps = { accountId: string; computers: Computer[]; computersLoading: boolean; computersUnavailable: boolean; revision: number };

/** Kampanyalar benzeri akış: tüm oyunların paylaşılmış deneyimleri; oyun, bilgisayar ve benzerlik filtreleri. */
export function ExperienceFeed({ accountId, computers, computersLoading, computersUnavailable, revision }: FeedProps) {
  const t = useTranslations("Performance.experiences");
  const [game, setGame] = useState<GameChoice | null>(null);
  // null = kullanıcı dokunmadı: ilk bilgisayar seçili gelir ki benzer sistem rozetleri hemen görünsün.
  const [computerChoice, setComputerChoice] = useState<string | null>(null);
  const [similarOnly, setSimilarOnly] = useState(false);
  const [resolution, setResolution] = useState("");
  const [preset, setPreset] = useState<GraphicsPreset | "">("");
  const [page, setPage] = useState(0);
  const computerId = computerChoice ?? computers[0]?.id ?? "";
  const onlySimilar = similarOnly && Boolean(computerId);
  const filtered = Boolean(game || resolution || preset || onlySimilar);
  const key = [accountId, revision, game?.gameId, computerId, onlySimilar, resolution, preset, page].join("|");
  const result = usePerformanceQuery(key, (signal) => performanceApi.experiences({
    gameId: game?.gameId, hardwareProfileId: computerId || undefined, similarOnly: onlySimilar,
    resolution: resolution || undefined, graphicsPreset: preset || undefined, page
  }, signal), !computersLoading);
  function change<T>(setter: (value: T) => void) { return (value: T) => { setter(value); setPage(0); }; }
  function clear() { setGame(null); setSimilarOnly(false); setResolution(""); setPreset(""); setPage(0); }
  const data = result.data;
  return <section aria-labelledby="experience-feed" className="space-y-4">
    <h2 id="experience-feed" className="sr-only">{t("discoveryTitle")}</h2>
    <div className="grid items-end gap-3 @xl:grid-cols-2 @4xl:grid-cols-4">
      <GameSearchField label={t("game")} value={game} onChange={change(setGame)} />
      <div>
        <label htmlFor="discover-computer" className="mb-1.5 block text-sm font-medium text-text-primary">{t("myComputer")}</label>
        <Select id="discover-computer" value={computerId} onChange={change(setComputerChoice)} disabled={computersLoading || computersUnavailable}
          options={[{ value: "", label: t("noComputerSelected") }, ...computers.map((item) => ({ value: item.id, label: item.name }))]} />
      </div>
      <ResolutionSelect id="discover-resolution" label={t("resolution")} allLabel={t("all")} value={resolution} onChange={change(setResolution)} />
      <PresetSelect id="discover-preset" label={t("graphics")} allLabel={t("all")} value={preset} onChange={change(setPreset)} />
    </div>
    <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
      <Checkbox label={t("similarOnly")} hint={computerId ? t("similarOnlyHint") : t("similarOnlyNeedsComputer")} checked={onlySimilar} disabled={!computerId}
        onChange={(event) => change(setSimilarOnly)(event.target.checked)} />
      <div className="ms-auto flex items-center gap-3">
        {data ? <p className="text-sm text-text-secondary" role="status">{t("count", { count: data.totalElements })}</p> : null}
        {filtered ? <button type="button" className={control} onClick={clear}>{t("clearFilters")}</button> : null}
      </div>
    </div>
    {!computersLoading && !computersUnavailable && computers.length === 0
      ? <p className="text-sm text-text-secondary">{t("noComputers")} <Link href="/profile/computers" className="font-semibold text-brand-text hover:underline">{t("goToComputers")}</Link></p>
      : null}
    {result.loading && !data ? <div className="grid gap-4 @xl:grid-cols-2 @4xl:grid-cols-3" aria-busy="true" aria-label={t("loading")}>
      {Array.from({ length: 6 }, (_, index) => <CardSkeleton key={index} />)}
    </div> : null}
    {result.error ? <PerformanceError error={result.error} retry={result.reload} /> : null}
    {data && data.items.length === 0 ? <div role="status" className="space-y-1 rounded-panel border border-dashed border-border p-5 text-sm text-text-secondary">
      <p className="font-semibold text-text-primary">{t(filtered ? "emptyFilteredTitle" : "emptyTitle")}</p>
      <p>{t(onlySimilar ? "emptySimilar" : filtered ? "emptyFiltered" : "emptyDescription")}</p>
    </div> : null}
    {data?.items.length ? <ul className="grid gap-4 @xl:grid-cols-2 @4xl:grid-cols-3">
      {data.items.map((item) => <li key={item.id} className="contents"><ExperienceCard item={item} /></li>)}
    </ul> : null}
    {data && (page > 0 || data.hasNext) ? <nav aria-label={t("pagination")} className="flex gap-2">
      <button type="button" className={control} disabled={page === 0} onClick={() => setPage(page - 1)}>{t("previous")}</button>
      <button type="button" className={control} disabled={!data.hasNext} onClick={() => setPage(page + 1)}>{t("next")}</button>
    </nav> : null}
  </section>;
}
