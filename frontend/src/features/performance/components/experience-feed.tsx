"use client";

import { PageNavigation } from "@/shared/components/ui/page-navigation";
import { useState } from "react";
import { useTranslations } from "next-intl";
import { FilterToolbar } from "@/shared/components/ui/filter-toolbar";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { ViewToggle, type ViewMode } from "@/shared/components/ui/view-toggle";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { GameChoice, GraphicsPreset } from "../types/performance";
import { ExperienceList } from "./experience-card";
import { GameSearchField, PresetSelect, ResolutionSelect } from "./experience-fields";
import { control, PerformanceError } from "./performance-ui";

function CardSkeleton() {
  return <div className="h-40 animate-pulse rounded-panel border border-border bg-surface-elevated motion-reduce:animate-none" aria-hidden="true" />;
}

type FeedProps = { accountId: string; revision: number; onShare: () => void };

/**
 * Performans akışı: tüm oyunların paylaşılmış deneyimleri. Araç çubuğu Kampanyalar ile ortaktır (FilterToolbar): solda
 * Filtreler ve oyun araması, sağda "Deneyim paylaş" ve görünüm seçici. Çözünürlük ve grafik ayarı filtreleri açılır paneldedir;
 * değerler panel kapanınca korunur, değişiklik hemen uygulanır. Görünür sonuç sayısı yoktur (ekran okuyucuya nazik duyuru).
 */
export function ExperienceFeed({ accountId, revision, onShare }: FeedProps) {
  const t = useTranslations("Performance.experiences");
  const [game, setGame] = useState<GameChoice | null>(null);
  const [resolution, setResolution] = useState("");
  const [preset, setPreset] = useState<GraphicsPreset | "">("");
  const [page, setPage] = useState(0);
  const [view, setView] = useState<ViewMode>("grid");
  const [panelOpen, setPanelOpen] = useState(false);
  const filtered = Boolean(game || resolution || preset);
  const activeFilters = (resolution ? 1 : 0) + (preset ? 1 : 0);
  const key = [accountId, revision, game?.gameId, resolution, preset, page].join("|");
  const result = usePerformanceQuery(key, (signal) => performanceApi.experiences({
    gameId: game?.gameId, resolution: resolution || undefined, graphicsPreset: preset || undefined, page
  }, signal));
  function change<T>(setter: (value: T) => void) { return (value: T) => { setter(value); setPage(0); }; }
  function clearPanel() { setResolution(""); setPreset(""); setPage(0); }
  function clearAll() { setGame(null); clearPanel(); }
  const data = result.data;
  return <section aria-labelledby="experience-feed" className="space-y-5">
    <h2 id="experience-feed" className="sr-only">{t("discoveryTitle")}</h2>
    <FilterToolbar
      filter={{ open: panelOpen, onToggle: () => setPanelOpen((open) => !open), panelId: "performance-filter-panel", label: t("filters"), count: activeFilters }}
      search={<GameSearchField label={t("game")} value={game} onChange={change(setGame)} />}
      actions={<button type="button" className={ovalButtonClass({ variant: "primary", size: "compact" })} onClick={onShare}><Icon name="plus" className="size-4" />{t("shareAction")}</button>}
      views={<div className="w-44 shrink-0"><ViewToggle fill value={view} onChange={setView} groupLabel={t("view")} gridLabel={t("viewGrid")} listLabel={t("viewList")} /></div>}
      panel={<div className="mt-3 flex flex-wrap items-end gap-4 rounded-2xl border border-border bg-surface p-4">
        <div className="w-full sm:w-60"><ResolutionSelect id="discover-resolution" label={t("resolution")} allLabel={t("all")} value={resolution} onChange={change(setResolution)} /></div>
        <div className="w-full sm:w-60"><PresetSelect id="discover-preset" label={t("graphics")} allLabel={t("all")} value={preset} onChange={change(setPreset)} /></div>
        {activeFilters > 0 ? <button type="button" className={ovalButtonClass({ variant: "outline", size: "compact" })} onClick={clearPanel}>{t("clearFilters")}</button> : null}
      </div>}
    />
    <p role="status" aria-live="polite" className="sr-only">{data ? t("count", { count: data.totalElements }) : ""}</p>
    {result.loading && !data ? <div className="grid gap-4 @xl:grid-cols-2 @4xl:grid-cols-3" aria-busy="true" aria-label={t("loading")}>
      {Array.from({ length: 6 }, (_, index) => <CardSkeleton key={index} />)}
    </div> : null}
    {result.error ? <PerformanceError error={result.error} retry={result.reload} /> : null}
    {data && data.items.length === 0 ? <div className="space-y-3">
      <div role="status" className="space-y-1 rounded-panel border border-dashed border-border p-5 text-sm text-text-secondary">
        <p className="font-semibold text-text-primary">{t(filtered ? "emptyFilteredTitle" : "emptyTitle")}</p>
        <p>{t(filtered ? "emptyFiltered" : "emptyDescription")}</p>
      </div>
      {filtered ? <button type="button" className={control} onClick={clearAll}>{t("clearFilters")}</button> : null}
    </div> : null}
    {data?.items.length ? <ExperienceList items={data.items} view={view} /> : null}
    {data && (page > 0 || data.hasNext) ? <PageNavigation label={t("pagination")} previous={t("previous")} next={t("next")}
      className="flex gap-2" buttonClassName={control} hasPrevious={!(page === 0)} hasNext={!(!data.hasNext)}
      onPrevious={() => setPage(page - 1)} onNext={() => setPage(page + 1)} /> : null}
  </section>;
}
