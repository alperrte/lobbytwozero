"use client";

import { useRef, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { Checkbox } from "@/shared/components/ui/checkbox";
import { Select } from "@/shared/components/ui/select";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import type { ExperienceValues, GameChoice, GraphicsPreset } from "../types/performance";
import { GameSearchField, HardwareSummary, inputClass, PresetSelect, RESOLUTION_PATTERN } from "./experience-fields";
import { control, PerformanceError, panel } from "./performance-ui";
import type { Computer } from "./use-computers";

export type ExperienceDraft = { resolution: string; preset: GraphicsPreset | ""; fps: string; note: string };

/** Returns validated values or the first invalid field name. */
export function parseDraft(draft: ExperienceDraft): { values: ExperienceValues } | { invalid: "resolution" | "preset" | "fps" } {
  const resolution = draft.resolution.trim().toLowerCase();
  if (!RESOLUTION_PATTERN.test(resolution)) return { invalid: "resolution" };
  if (!draft.preset) return { invalid: "preset" };
  const fps = Number(draft.fps.replace(",", "."));
  if (!draft.fps.trim() || !Number.isFinite(fps) || fps <= 0 || fps > 1000) return { invalid: "fps" };
  const note = draft.note.trim();
  return { values: { resolution, graphicsPreset: draft.preset, avgFps: fps, ...(note ? { note } : {}) } };
}

/** Shared value fields for publishing and editing; the hardware summary is never editable. */
export function ExperienceValueFields({ draft, onChange, invalid, idPrefix }: { draft: ExperienceDraft; onChange: (draft: ExperienceDraft) => void; invalid?: string; idPrefix: string }) {
  const t = useTranslations("Performance.experiences");
  return <div className="grid gap-4 md:grid-cols-3">
    <div>
      <label htmlFor={`${idPrefix}-resolution`} className="mb-1.5 block text-sm font-medium">{t("resolution")}</label>
      <input id={`${idPrefix}-resolution`} className={inputClass} value={draft.resolution} placeholder="1920x1080" inputMode="numeric" autoComplete="off"
        aria-invalid={invalid === "resolution"} aria-describedby={invalid === "resolution" ? `${idPrefix}-error` : undefined}
        onChange={(event) => onChange({ ...draft, resolution: event.target.value })} />
    </div>
    <PresetSelect id={`${idPrefix}-preset`} label={t("graphics")} value={draft.preset} onChange={(preset) => onChange({ ...draft, preset })} />
    <div>
      <label htmlFor={`${idPrefix}-fps`} className="mb-1.5 block text-sm font-medium">{t("avgFps")}</label>
      <input id={`${idPrefix}-fps`} className={inputClass} value={draft.fps} inputMode="decimal" autoComplete="off"
        aria-invalid={invalid === "fps"} aria-describedby={invalid === "fps" ? `${idPrefix}-error` : undefined}
        onChange={(event) => onChange({ ...draft, fps: event.target.value })} />
    </div>
    <div className="md:col-span-3">
      <label htmlFor={`${idPrefix}-note`} className="mb-1.5 block text-sm font-medium">{t("note")}</label>
      <textarea id={`${idPrefix}-note`} className={`${inputClass} min-h-20`} maxLength={500} value={draft.note}
        onChange={(event) => onChange({ ...draft, note: event.target.value })} />
    </div>
    {invalid ? <p id={`${idPrefix}-error`} role="alert" className="text-sm text-brand-text md:col-span-3">{t(`invalid.${invalid}`)}</p> : null}
  </div>;
}

const emptyDraft: ExperienceDraft = { resolution: "", preset: "", fps: "", note: "" };

export function ExperienceShare({ accountId, computers, computersLoading, onPublished }: { accountId: string; computers: Computer[]; computersLoading: boolean; onPublished: () => void }) {
  const t = useTranslations("Performance.experiences");
  const [open, setOpen] = useState(false);
  const [game, setGame] = useState<GameChoice | null>(null);
  const [computerId, setComputerId] = useState("");
  const [draft, setDraft] = useState<ExperienceDraft>(emptyDraft);
  const [consent, setConsent] = useState(false);
  const [invalid, setInvalid] = useState<string>();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();
  const [done, setDone] = useState(false);
  // The same request id is reused for a retry of identical content so a lost response never duplicates a report.
  const attempt = useRef<{ signature: string; id: string }>(undefined);
  const preview = usePerformanceQuery(`preview:${accountId}:${computerId}`, (signal) => performanceApi.experiencePreview(computerId, signal), Boolean(computerId));

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending || !game || !computerId) return;
    const parsed = parseDraft(draft);
    if ("invalid" in parsed) { setInvalid(parsed.invalid); return; }
    setInvalid(undefined);
    if (!consent) return;
    const signature = JSON.stringify([game.gameId, computerId, parsed.values]);
    if (attempt.current?.signature !== signature) attempt.current = { signature, id: crypto.randomUUID() };
    setPending(true);
    setError(undefined);
    try {
      await performanceApi.publishExperience({ ...parsed.values, clientRequestId: attempt.current.id, gameId: game.gameId, hardwareProfileId: computerId, consent: true }, new AbortController().signal);
      attempt.current = undefined;
      setDone(true);
      setOpen(false);
      setGame(null); setComputerId(""); setDraft(emptyDraft); setConsent(false);
      onPublished();
    } catch (cause) {
      setError(cause);
    } finally {
      setPending(false);
    }
  }

  const canPublish = Boolean(preview.data?.publishable);
  return <section aria-labelledby="experience-share" className={`${panel} space-y-4`}>
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div>
        <h2 id="experience-share" className="font-display text-2xl font-semibold">{t("shareTitle")}</h2>
        <p className="mt-1 text-sm text-text-secondary">{t("shareDescription")}</p>
      </div>
      {!open ? <button className={control} onClick={() => { setOpen(true); setDone(false); }}>{t("shareAction")}</button> : null}
    </div>
    {done ? <p role="status" className="text-sm font-medium text-success-text">{t("published")}</p> : null}
    {open ? <form className="space-y-4" onSubmit={submit} noValidate>
      <div className="grid gap-4 md:grid-cols-2">
        <GameSearchField label={t("game")} value={game} onChange={setGame} />
        <div>
          <label htmlFor="share-computer" className="mb-1.5 block text-sm font-medium">{t("myComputer")}</label>
          <Select id="share-computer" value={computerId} onChange={setComputerId} disabled={computersLoading}
            options={[{ value: "", label: t("chooseComputer") }, ...computers.map((item) => ({ value: item.id, label: item.name }))]} />
          {!computersLoading && computers.length === 0
            ? <p className="mt-2 text-sm text-text-secondary">{t("noComputers")} <Link href="/profile/computers" className="font-semibold text-brand-text hover:underline">{t("goToComputers")}</Link></p>
            : null}
        </div>
      </div>
      <ExperienceValueFields draft={draft} onChange={setDraft} invalid={invalid} idPrefix="share" />
      {computerId ? <div className="space-y-2 rounded-xl border border-border bg-surface-elevated p-4" aria-live="polite">
        <p className="text-sm font-semibold">{t("previewTitle")}</p>
        {preview.loading ? <p className="text-sm text-text-secondary">{t("searching")}</p>
          : preview.error ? <PerformanceError error={preview.error} retry={preview.reload} />
          : preview.data ? <>
            <HardwareSummary hardware={preview.data.hardware} />
            <p className="text-xs text-text-secondary">{canPublish ? t("previewHint") : t("previewEmpty")}</p>
          </> : null}
      </div> : null}
      <Checkbox label={t("consent")} hint={t("consentHint")} checked={consent} onChange={(event) => setConsent(event.target.checked)} />
      {error ? <PerformanceError error={error} /> : null}
      <div className="flex flex-wrap gap-2">
        <button type="submit" className={control} disabled={pending || !game || !computerId || !consent || !canPublish}>{pending ? t("publishing") : t("publish")}</button>
        <button type="button" className={control} disabled={pending} onClick={() => { setOpen(false); setError(undefined); }}>{t("cancel")}</button>
      </div>
    </form> : null}
  </section>;
}
