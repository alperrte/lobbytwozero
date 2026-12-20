"use client";

import { useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Link } from "@/shared/lib/i18n/navigation";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { MyExperience } from "../types/performance";
import { HardwareSummary } from "./experience-fields";
import { ExperienceValueFields, parseDraft, type ExperienceDraft } from "./experience-share";
import { PerformanceError, PerformanceLoading } from "./performance-ui";

function toDraft(item: MyExperience): ExperienceDraft {
  return { resolution: item.resolution, preset: item.graphicsPreset, fps: String(item.avgFps), note: item.note ?? "" };
}

const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
const secondary = ovalButtonClass({ variant: "secondary" });

function Row({ item, onChanged }: { item: MyExperience; onChanged: () => void }) {
  const t = useTranslations("Performance.experiences");
  const format = useFormatter();
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState(toDraft(item));
  const [invalid, setInvalid] = useState<string>();
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [confirmRepublish, setConfirmRepublish] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();
  const published = item.status === "PUBLISHED";

  async function run(action: () => Promise<unknown>, close?: () => void) {
    if (pending) return;
    setPending(true);
    setError(undefined);
    try { await action(); close?.(); onChanged(); } catch (cause) { setError(cause); } finally { setPending(false); }
  }
  function save() {
    const parsed = parseDraft(draft);
    if ("invalid" in parsed) { setInvalid(parsed.invalid); return; }
    setInvalid(undefined);
    void run(() => performanceApi.updateExperience(item.id, parsed.values, new AbortController().signal), () => setEditing(false));
  }
  const signal = () => new AbortController().signal;

  const date = (value: string) => format.dateTime(new Date(value), { dateStyle: "medium" });

  return <li className="space-y-3 rounded-2xl border border-border bg-surface p-5" data-testid="my-experience">
    <div className="flex flex-wrap items-start justify-between gap-3">
      <h3 className="min-w-0 break-words font-display text-lg font-semibold">
        <Link href={{ pathname: "/games/[gameId]", params: { gameId: item.gameId } }} className={`rounded-control underline-offset-2 hover:underline ${focusRing}`}>{item.gameTitle}</Link>
      </h3>
      <span className={`rounded-full border border-border px-2.5 py-0.5 text-xs font-medium ${published ? "text-success-text" : "text-text-secondary"}`}>{t(`status.${item.status}`)}</span>
    </div>
    <HardwareSummary hardware={item.hardware} />
    {editing ? <>
      <ExperienceValueFields draft={draft} onChange={setDraft} invalid={invalid} idPrefix={`edit-${item.id}`} />
      <div className="flex flex-wrap gap-2">
        <button type="button" className={ovalButtonClass({ variant: "primary" })} disabled={pending} onClick={save}>{t("save")}</button>
        <button type="button" className={secondary} disabled={pending} onClick={() => { setEditing(false); setDraft(toDraft(item)); setInvalid(undefined); }}>{t("cancel")}</button>
      </div>
    </> : <>
      <p className="text-sm"><span className="font-semibold">{item.avgFps} FPS</span> · {item.resolution} · {t(`preset.${item.graphicsPreset}`)}</p>
      {item.note ? <p className="whitespace-pre-wrap break-words text-sm text-text-secondary">{item.note}</p> : null}
      <p className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-text-secondary">
        {item.publishedAt ? <span>{t("publishedOn", { date: date(item.publishedAt) })}</span> : <span>{t("createdOn", { date: date(item.createdAt) })}</span>}
        {item.updatedAt !== item.createdAt ? <span>{t("updatedOn", { date: date(item.updatedAt) })}</span> : null}
      </p>
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" className={secondary} disabled={pending} onClick={() => setEditing(true)}>{t("edit")}</button>
        {published
          ? <button type="button" className={secondary} disabled={pending} onClick={() => void run(() => performanceApi.unpublishExperience(item.id, signal()))}>{t("unpublish")}</button>
          : <button type="button" className={secondary} disabled={pending} onClick={() => setConfirmRepublish(true)}>{t("republish")}</button>}
        <button type="button" className={ovalButtonClass({ variant: "destructive" })} disabled={pending} onClick={() => setConfirmDelete(true)}>{t("delete")}</button>
      </div>
    </>}
    {error && !confirmRepublish ? <PerformanceError error={error} /> : null}
    {confirmRepublish ? <ConfirmDialog title={t("republishTitle")} description={t("republishDescription")} confirmLabel={t("republish")}
      cancelLabel={t("cancel")} busy={pending} onCancel={() => { setError(undefined); setConfirmRepublish(false); }}
      onConfirm={() => void run(() => performanceApi.republishExperience(item.id, signal()), () => setConfirmRepublish(false))}>
      <PerformanceError error={error} />
    </ConfirmDialog> : null}
    {confirmDelete ? <ConfirmDialog tone="danger" title={t("deleteTitle")} description={t("deleteDescription")} confirmLabel={t("delete")} cancelLabel={t("cancel")} busy={pending}
      onCancel={() => setConfirmDelete(false)} onConfirm={() => void run(() => performanceApi.deleteExperience(item.id, signal()), () => setConfirmDelete(false))} /> : null}
  </li>;
}

/**
 * Profil > Performans Değerlendirmelerim: oturum sahibinin kendi paylaştığı performans deneyimleri (`GET /experiences/mine`).
 * Her kart oyuna bağlanır; düzenle, yayından kaldır / yeniden yayımla ve sil eylemleri Hardware düğme sistemini kullanır.
 */
export function MyExperiences({ accountId }: { accountId: string }) {
  const t = useTranslations("Performance.experiences");
  const result = usePerformanceQuery(`mine:${accountId}`, (signal) => performanceApi.myExperiences(signal));
  return <section aria-labelledby="my-experiences" className="space-y-5">
    <div>
      <h2 id="my-experiences" className="font-display text-2xl font-semibold">{t("mineTitle")}</h2>
      <p className="mt-1 text-sm text-text-secondary">{t("mineDescription")}</p>
    </div>
    {result.loading ? <PerformanceLoading />
      : result.error ? <PerformanceError error={result.error} retry={result.reload} />
      : result.data?.length === 0 ? <div role="status" className="space-y-1 rounded-2xl border border-dashed border-border p-5 text-sm text-text-secondary">
        <p className="font-semibold text-text-primary">{t("mineEmpty")}</p>
        <p>{t("mineEmptyHint")} <Link href="/performance/dashboard" className={`rounded-control font-semibold text-brand-text hover:underline ${focusRing}`}>{t("mineEmptyAction")}</Link></p>
      </div>
      : <ul className="space-y-4">{result.data?.map((item) => <Row key={`${item.id}:${item.version}`} item={item} onChanged={result.reload} />)}</ul>}
  </section>;
}
