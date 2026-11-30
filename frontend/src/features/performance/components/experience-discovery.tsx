"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { Select } from "@/shared/components/ui/select";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { GameChoice, GraphicsPreset, SharedExperience } from "../types/performance";
import { GameSearchField, HardwareSummary, PresetSelect, ResolutionSelect } from "./experience-fields";
import { control, PerformanceError, PerformanceLoading, panel } from "./performance-ui";
import type { Computer } from "./use-computers";

export function ExperienceCard({ item }: { item: SharedExperience }) {
  const t = useTranslations("Performance.experiences");
  return <li className="space-y-3 rounded-xl border border-border bg-surface-elevated p-4" data-testid="experience-card">
    <div className="flex flex-wrap items-center justify-between gap-2">
      <p className="font-display text-lg font-semibold">{item.gameTitle}</p>
      <span className="rounded-full border border-border px-2.5 py-0.5 text-xs font-medium text-text-secondary">{t("declared")}</span>
    </div>
    {item.matchReasons.length > 0
      ? <p className="text-sm font-medium text-brand-text">{t(`match.${[...item.matchReasons].sort().join("_")}`)}</p>
      : null}
    <HardwareSummary hardware={item.hardware} />
    <p className="text-sm"><span className="font-semibold">{item.avgFps} FPS</span> · {item.resolution} · {t(`preset.${item.graphicsPreset}`)}</p>
    {item.note ? <p className="whitespace-pre-wrap break-words text-sm text-text-secondary">{item.note}</p> : null}
    <p className="text-xs text-text-secondary">{t("hardwareFrozen")}{item.mine ? ` · ${t("mine")}` : ""}</p>
  </li>;
}

export function ExperienceDiscovery({ accountId, computers, computersLoading, revision }: { accountId: string; computers: Computer[]; computersLoading: boolean; revision: number }) {
  const t = useTranslations("Performance.experiences");
  const [game, setGame] = useState<GameChoice | null>(null);
  const [computerId, setComputerId] = useState("");
  const [resolution, setResolution] = useState("");
  const [preset, setPreset] = useState<GraphicsPreset | "">("");
  const [page, setPage] = useState(0);
  const key = [accountId, revision, game?.gameId, computerId, resolution, preset, page].join("|");
  const result = usePerformanceQuery(key, (signal) => performanceApi.experiences({ gameId: game!.gameId, hardwareProfileId: computerId || undefined, resolution: resolution || undefined, graphicsPreset: preset || undefined, page }, signal), Boolean(game));
  function change<T>(setter: (value: T) => void) { return (value: T) => { setter(value); setPage(0); }; }
  return <section aria-labelledby="experience-discovery" className={`${panel} space-y-4`}>
    <div>
      <h2 id="experience-discovery" className="font-display text-2xl font-semibold">{t("discoveryTitle")}</h2>
      <p className="mt-1 text-sm text-text-secondary">{t("discoveryDescription")}</p>
    </div>
    <div className="grid gap-4 md:grid-cols-2">
      <GameSearchField label={t("game")} value={game} onChange={change(setGame)} />
      <div>
        <label htmlFor="discover-computer" className="mb-1.5 block text-sm font-medium text-text-primary">{t("myComputer")}</label>
        <Select id="discover-computer" value={computerId} onChange={change(setComputerId)} disabled={computersLoading}
          options={[{ value: "", label: t("noComputerSelected") }, ...computers.map((item) => ({ value: item.id, label: item.name }))]} />
        {!computersLoading && computers.length === 0
          ? <p className="mt-2 text-sm text-text-secondary">{t("noComputers")} <Link href="/profile/computers" className="font-semibold text-brand-text hover:underline">{t("goToComputers")}</Link></p>
          : null}
      </div>
      <ResolutionSelect id="discover-resolution" label={t("resolution")} allLabel={t("all")} value={resolution} onChange={change(setResolution)} />
      <PresetSelect id="discover-preset" label={t("graphics")} allLabel={t("all")} value={preset} onChange={change(setPreset)} />
    </div>
    {!game ? <p className="text-sm text-text-secondary">{t("pickGameFirst")}</p>
      : result.loading ? <PerformanceLoading />
      : result.error ? <PerformanceError error={result.error} retry={result.reload} />
      : result.data && result.data.items.length === 0 ? <div role="status" className="rounded-xl border border-dashed border-border p-4 text-sm text-text-secondary">
        <p>{t("empty", { game: game.title })}</p>
        {computerId || resolution || preset ? <p className="mt-1">{t("emptyFiltered")}</p> : null}
      </div>
      : <div className="space-y-3">
        <p className="text-sm text-text-secondary" role="status">{t("count", { count: result.data?.totalElements ?? 0 })}</p>
        <ul className="grid gap-3 lg:grid-cols-2">{result.data?.items.map((item) => <ExperienceCard key={item.id} item={item} />)}</ul>
        {result.data && (page > 0 || result.data.hasNext) ? <div className="flex gap-2">
          <button className={control} disabled={page === 0} onClick={() => setPage(page - 1)}>{t("previous")}</button>
          <button className={control} disabled={!result.data.hasNext} onClick={() => setPage(page + 1)}>{t("next")}</button>
        </div> : null}
      </div>}
  </section>;
}
