"use client";

import { useFormatter, useTranslations } from "next-intl";
import { AuthorByline, type AuthorProfile } from "@/shared/components/ui/author-byline";
import { useAuthorProfiles } from "@/features/user/hooks/use-author-profiles";
import type { ViewMode } from "@/shared/components/ui/view-toggle";
import type { SharedExperience } from "../types/performance";

function hardwareLine(item: SharedExperience, unknown: string) {
  const { cpuName, gpuName, ramGb } = item.hardware;
  return [gpuName, cpuName, ramGb === null ? null : `${ramGb} GB`].map((value) => value ?? unknown).join(" · ");
}

/**
 * Paylaşılmış deneyim kartı: üstte yazar satırı (avatar + ad) ve yayın tarihi, altında oyun, FPS, ayarlar, donanım özeti ve not.
 * Yazar kartı çağıran `ExperienceList` tarafından sayfa başına tek toplu istekle çözülür; çözülemeyen yazar nötr etiketle görünür.
 */
export function ExperienceCard({ item, view = "grid", profile, resolved }: { item: SharedExperience; view?: ViewMode; profile: AuthorProfile | undefined; resolved: boolean }) {
  const authorText = useTranslations("Hardware.author");
  const t = useTranslations("Performance.experiences");
  const format = useFormatter();
  const list = view === "list";
  return <article className="flex min-w-0 flex-col gap-3 rounded-panel border border-border bg-surface p-4" data-testid="experience-card" data-view={view}>
    <div className="flex items-center justify-between gap-3">
      <div className="flex min-w-0"><AuthorByline unavailableLabel={authorText("unavailable")} profile={profile} resolved={resolved} own={item.mine} /></div>
      <time dateTime={item.publishedAt} className="shrink-0 text-xs text-text-secondary">{format.dateTime(new Date(item.publishedAt), { dateStyle: "medium" })}</time>
    </div>
    <div className={`flex min-w-0 flex-1 flex-col gap-3 ${list ? "@2xl:flex-row @2xl:items-center @2xl:gap-6" : ""}`}>
      <header className={`flex items-start justify-between gap-2 ${list ? "@2xl:w-64 @2xl:shrink-0" : ""}`}>
        <h3 className="min-w-0 break-words font-display text-lg font-semibold leading-snug">{item.gameTitle}</h3>
        <p className="shrink-0 font-display text-2xl font-semibold leading-none">{item.avgFps}{" "}<span className="text-xs font-medium text-text-secondary">FPS</span></p>
      </header>
      <ul className="flex flex-wrap gap-2 text-xs font-medium" aria-label={t("settings")}>
        <li className="rounded-full border border-border bg-surface-elevated px-2.5 py-0.5">{item.resolution}</li>
        <li className="rounded-full border border-border bg-surface-elevated px-2.5 py-0.5">{t(`preset.${item.graphicsPreset}`)}</li>
      </ul>
      <p className="break-words text-sm text-text-secondary">{hardwareLine(item, t("notSpecified"))}</p>
      {item.note ? <p className="whitespace-pre-wrap break-words text-sm">{item.note}</p> : null}
      <p className={list ? "text-xs text-text-secondary @2xl:ms-auto @2xl:shrink-0" : "mt-auto text-xs text-text-secondary"}>{t("declared")}{item.mine ? ` · ${t("mine")}` : ""}</p>
    </div>
  </article>;
}

/** Bir sayfadaki deneyimleri çizer; yazar kartlarını TEK toplu istekle çözer (Oyunlar detayı ve Performans akışı ortak kullanır). */
export function ExperienceList({ items, view = "grid" }: { items: SharedExperience[]; view?: ViewMode }) {
  const { profiles, resolved } = useAuthorProfiles(items.map((item) => item.authorId));
  return <ul className={view === "list" ? "grid gap-3" : "grid gap-4 @xl:grid-cols-2 @4xl:grid-cols-3"}>
    {items.map((item) => <li key={item.id} className="contents">
      <ExperienceCard item={item} view={view} profile={item.authorId ? profiles.get(item.authorId.toLowerCase()) : undefined} resolved={resolved} />
    </li>)}
  </ul>;
}
