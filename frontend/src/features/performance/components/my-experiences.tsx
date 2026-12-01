"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { MyExperience } from "../types/performance";
import { HardwareSummary } from "./experience-fields";
import { ExperienceValueFields, parseDraft, type ExperienceDraft } from "./experience-share";
import { control, PerformanceError, PerformanceLoading, panel } from "./performance-ui";

function toDraft(item: MyExperience): ExperienceDraft {
  return { resolution: item.resolution, preset: item.graphicsPreset, fps: String(item.avgFps), note: item.note ?? "" };
}

function Row({ item, onChanged }: { item: MyExperience; onChanged: () => void }) {
  const t = useTranslations("Performance.experiences");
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

  return <li className="space-y-3 rounded-xl border border-border bg-surface-elevated p-4" data-testid="my-experience">
    <div className="flex flex-wrap items-center justify-between gap-2">
      <p className="font-display text-lg font-semibold">{item.gameTitle}</p>
      <span className="rounded-full border border-border px-2.5 py-0.5 text-xs font-medium">{t(`status.${item.status}`)}</span>
    </div>
    <HardwareSummary hardware={item.hardware} />
    {editing ? <>
      <ExperienceValueFields draft={draft} onChange={setDraft} invalid={invalid} idPrefix={`edit-${item.id}`} />
      <div className="flex flex-wrap gap-2">
        <button className={control} disabled={pending} onClick={save}>{t("save")}</button>
        <button className={control} disabled={pending} onClick={() => { setEditing(false); setDraft(toDraft(item)); setInvalid(undefined); }}>{t("cancel")}</button>
      </div>
    </> : <>
      <p className="text-sm"><span className="font-semibold">{item.avgFps} FPS</span> · {item.resolution} · {t(`preset.${item.graphicsPreset}`)}</p>
      {item.note ? <p className="whitespace-pre-wrap break-words text-sm text-text-secondary">{item.note}</p> : null}
      <div className="flex flex-wrap gap-2">
        <button className={control} disabled={pending} onClick={() => setEditing(true)}>{t("edit")}</button>
        {published
          ? <button className={control} disabled={pending} onClick={() => void run(() => performanceApi.unpublishExperience(item.id, signal()))}>{t("unpublish")}</button>
          : <button className={control} disabled={pending} onClick={() => setConfirmRepublish(true)}>{t("republish")}</button>}
        <button className={control} disabled={pending} onClick={() => setConfirmDelete(true)}>{t("delete")}</button>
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

export function MyExperiences({ accountId, revision, onChanged }: { accountId: string; revision: number; onChanged: () => void }) {
  const t = useTranslations("Performance.experiences");
  const result = usePerformanceQuery(`mine:${accountId}:${revision}`, (signal) => performanceApi.myExperiences(signal));
  return <section aria-labelledby="my-experiences" className={`${panel} space-y-4`}>
    <div>
      <h2 id="my-experiences" className="font-display text-2xl font-semibold">{t("mineTitle")}</h2>
      <p className="mt-1 text-sm text-text-secondary">{t("mineDescription")}</p>
    </div>
    {result.loading ? <PerformanceLoading />
      : result.error ? <PerformanceError error={result.error} retry={result.reload} />
      : result.data?.length === 0 ? <p role="status" className="text-sm text-text-secondary">{t("mineEmpty")}</p>
      : <ul className="grid gap-3 lg:grid-cols-2">{result.data?.map((item) => <Row key={`${item.id}:${item.version}`} item={item} onChanged={() => { result.reload(); onChanged(); }} />)}</ul>}
  </section>;
}
