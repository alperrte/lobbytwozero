"use client";
import { useCallback, useEffect, useRef, useState, useSyncExternalStore, type FormEvent } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { Select } from "@/shared/components/ui/select";
import { useHardwareMutation } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { clearDealDraft, loadDealDraft, saveDealDraft, type DealDraft } from "../services/deal-draft";
import { safeExternalUrl } from "../schemas/hardware";
import { dealCategories, dealCurrencies, dealReportReasons, type DealCategory, type DealCurrency, type DealPost, type DealPostInput } from "../types/hardware";
import { input, ovalButton, ovalPrimaryButton, Field, HardwareDialog, HardwareError } from "./hardware-ui";

const ovalInput = `${input} rounded-xl px-4 py-3`;
function toLocalInput(iso: string | null | undefined) {
  if (!iso) return "";
  const date = new Date(iso);
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
const optional = (value: FormDataEntryValue | null) => {
  const text = String(value ?? "").trim();
  return text === "" ? undefined : text;
};
const price = (value: FormDataEntryValue | null) => {
  const text = optional(value)?.replace(",", ".");
  if (text === undefined) return undefined;
  const number = Number(text);
  return Number.isFinite(number) ? number : Number.NaN;
};

type BodyProps = { post?: DealPost; initial?: DealDraft; onChanged?: () => void; onDone: () => void; onCancel: () => void };

/**
 * Gönderi formu: düzenleme penceresi ve tam sayfa oluşturma ekranı aynı gövdeyi kullanır.
 * Fiyat ve bağlantı kullanıcı beyanıdır; sunucu bağlantıyı asla çağırmaz.
 * Yeni gönderide taslak otomatik olarak yalnız bu tarayıcıda (24 saat) saklanır.
 */
function DealPostFormBody({ post, initial, onChanged, onDone, onCancel }: BodyProps) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const mutation = useHardwareMutation(onChanged);
  const [category, setCategory] = useState<DealCategory>(post?.category ?? initial?.category ?? "OTHER");
  const [currency, setCurrency] = useState<DealCurrency>(post?.currency ?? initial?.currency ?? "TRY");
  const [formError, setFormError] = useState<string>();
  const [savedAt, setSavedAt] = useState<number | undefined>(initial?.savedAt);
  const formRef = useRef<HTMLFormElement>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const drafting = !post;
  const initialEndsAt = post ? toLocalInput(post.endsAt) : initial?.endsAt ?? "";

  const persist = useCallback(() => {
    const form = formRef.current;
    if (!drafting || !form) return;
    const data = new FormData(form);
    const text = (name: string) => String(data.get(name) ?? "");
    setSavedAt(saveDealDraft({ category, currency, title: text("title"), body: text("body"), sourceName: text("sourceName"),
      sourceUrl: text("sourceUrl"), oldPrice: text("oldPrice"), newPrice: text("newPrice"), endsAt: text("endsAt") }));
  }, [category, currency, drafting]);
  const schedule = useCallback(() => {
    clearTimeout(timer.current);
    timer.current = setTimeout(persist, 500);
  }, [persist]);
  // Kategori ve para birimi seçimi form `input` olayı üretmez; değişince taslak da güncellenir (ilk çizimde değil).
  const mounted = useRef(false);
  useEffect(() => {
    if (!mounted.current) { mounted.current = true; return; }
    if (drafting) schedule();
  }, [category, currency, drafting, schedule]);
  useEffect(() => () => clearTimeout(timer.current), []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const oldPrice = price(data.get("oldPrice"));
    const newPrice = price(data.get("newPrice"));
    const sourceUrl = optional(data.get("sourceUrl"));
    const endsAtText = optional(data.get("endsAt"));
    if ((oldPrice !== undefined && Number.isNaN(oldPrice)) || (newPrice !== undefined && Number.isNaN(newPrice))) return setFormError(t("deals.form.priceInvalid"));
    if (sourceUrl !== undefined && !safeExternalUrl(sourceUrl)) return setFormError(t("deals.form.urlInvalid"));
    setFormError(undefined);
    const hasPrice = oldPrice !== undefined || newPrice !== undefined;
    const body: DealPostInput = {
      category,
      title: String(data.get("title") ?? "").trim(),
      body: String(data.get("body") ?? "").trim(),
      sourceName: optional(data.get("sourceName")),
      sourceUrl,
      oldPrice,
      newPrice,
      currency: hasPrice ? currency : undefined,
      endsAt: endsAtText === initialEndsAt && post?.endsAt ? post.endsAt
        : endsAtText ? new Date(endsAtText).toISOString() : undefined
    };
    const response = await mutation.run(() => post ? hardwareApi.updateDealPost(post.id, { ...body, postVersion: post.version }) : hardwareApi.createDealPost(body));
    if (response) {
      clearTimeout(timer.current);
      if (drafting) clearDealDraft();
      onDone();
    }
  }
  function discard() {
    clearTimeout(timer.current);
    clearDealDraft();
    formRef.current?.reset();
    setCategory("OTHER");
    setCurrency("TRY");
    setSavedAt(undefined);
  }

  return <form ref={formRef} className="space-y-5" onSubmit={submit} onInput={drafting ? schedule : undefined}>
    <Field label={t("deals.form.category")}>
      <Select options={dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))} value={category} onChange={(value) => setCategory(value as DealCategory)} disabled={mutation.pending} />
    </Field>
    <Field label={t("deals.form.title")}>
      <input required name="title" minLength={3} maxLength={160} defaultValue={post?.title ?? initial?.title} className={ovalInput} disabled={mutation.pending} />
    </Field>
    <Field label={t("deals.form.body")} hint={t("deals.form.bodyHint")}>
      <textarea required name="body" minLength={10} maxLength={5000} rows={6} defaultValue={post?.body ?? initial?.body} className={`${ovalInput} resize-y`} disabled={mutation.pending} />
    </Field>
    <div className="grid gap-4 sm:grid-cols-2">
      <Field label={t("deals.form.sourceName")}>
        <input name="sourceName" maxLength={80} defaultValue={post?.sourceName ?? initial?.sourceName ?? ""} className={ovalInput} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.form.sourceUrl")} hint={t("deals.form.sourceUrlHint")}>
        <input name="sourceUrl" type="url" inputMode="url" maxLength={2048} placeholder="https://" defaultValue={post?.sourceUrl ?? initial?.sourceUrl ?? ""} className={ovalInput} disabled={mutation.pending} />
      </Field>
    </div>
    <div className="grid gap-4 sm:grid-cols-3">
      <Field label={t("deals.form.oldPrice")}>
        <input name="oldPrice" inputMode="decimal" defaultValue={post?.oldPrice ?? initial?.oldPrice ?? ""} className={ovalInput} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.form.newPrice")}>
        <input name="newPrice" inputMode="decimal" defaultValue={post?.newPrice ?? initial?.newPrice ?? ""} className={ovalInput} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.form.currency")}>
        <Select options={dealCurrencies.map((value) => ({ value, label: value }))} value={currency} onChange={(value) => setCurrency(value as DealCurrency)} disabled={mutation.pending} />
      </Field>
    </div>
    <Field label={t("deals.form.endsAt")} hint={t("deals.form.priceHint")}>
      <input name="endsAt" type="datetime-local" defaultValue={initialEndsAt} className={ovalInput} disabled={mutation.pending} />
    </Field>
    {formError ? <p role="alert" className="text-sm text-warning">{formError}</p> : null}
    <HardwareError error={mutation.error} messages={{
      409: { title: t("deals.errors.conflictTitle"), description: t("deals.errors.conflictDescription") },
      429: { title: t("deals.errors.limitTitle"), description: t("deals.errors.limitDescription") }
    }} />
    <div className="flex flex-wrap items-center justify-between gap-3">
      <p role="status" className="text-xs text-text-secondary">
        {drafting ? savedAt ? t("deals.draft.saved", { time: format.dateTime(new Date(savedAt), { timeStyle: "short" }) }) : t("deals.draft.hint") : null}
      </p>
      <div className="flex flex-wrap justify-end gap-2">
        {drafting ? <button className={ovalButton} type="button" disabled={mutation.pending || savedAt === undefined} onClick={discard}>{t("deals.draft.discard")}</button> : null}
        <button className={ovalButton} type="button" disabled={mutation.pending} onClick={onCancel}>{t("common.cancel")}</button>
        <button className={ovalPrimaryButton} disabled={mutation.pending}>{t(mutation.pending ? "common.saving" : post ? "common.save" : "deals.form.publish")}</button>
      </div>
    </div>
  </form>;
}

/** Düzenleme penceresi (yalnız mevcut gönderi). */
export function DealPostForm({ post, onClose, onSaved }: { post: DealPost; onClose: () => void; onSaved: () => void }) {
  const t = useTranslations("Hardware");
  return <HardwareDialog title={t("deals.form.editTitle")} onClose={onClose} wide>
    <DealPostFormBody post={post} onChanged={onSaved} onDone={onClose} onCancel={onClose} />
  </HardwareDialog>;
}

/** Yeni gönderi: tam sayfa form. Önceki taslak (24 saat) tarayıcı depolamasından yüklenir; sunucuda saklanmaz. */
function DealCreateFormClient({ onCancel, onSaved }: { onCancel: () => void; onSaved: () => void }) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const [draft] = useState(() => loadDealDraft());
  return <>
    {draft ? <p role="status" className="mb-5 rounded-control border border-border bg-surface-elevated px-4 py-3 text-sm text-text-secondary">
      {t("deals.draft.restored", { time: format.dateTime(new Date(draft.savedAt), { dateStyle: "medium", timeStyle: "short" }) })}
    </p> : null}
    <DealPostFormBody initial={draft} onDone={onSaved} onCancel={onCancel} />
  </>;
}

const subscribeNever = () => () => undefined;
/** Taslak yalnız tarayıcıda okunur; sunucu çiziminde form çizilmez (hydration uyuşmazlığı olmaz). */
export function DealCreateForm(props: { onCancel: () => void; onSaved: () => void }) {
  const client = useSyncExternalStore(subscribeNever, () => true, () => false);
  return client ? <DealCreateFormClient {...props} /> : null;
}

/** Gönderi veya yorum raporu; sebep kümesi inceleme raporlarından farklıdır. */
export function DealReportForm({ postId, commentId, onClose }: { postId: string; commentId?: string; onClose: () => void }) {
  const t = useTranslations("Hardware");
  const mutation = useHardwareMutation();
  const [reason, setReason] = useState<string>(dealReportReasons[0]);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const details = optional(new FormData(event.currentTarget).get("details"));
    await mutation.run(() => commentId ? hardwareApi.reportDealComment(postId, commentId, { reason, details }) : hardwareApi.reportDealPost(postId, { reason, details }));
  }
  const done = mutation.success;
  return <HardwareDialog title={t("deals.report.title")} onClose={onClose} busy={mutation.pending}>
    {done ? <>
      <p role="status" className="text-sm leading-6 text-text-secondary">{t("deals.report.done")}</p>
      <div className="flex justify-end"><button className={ovalPrimaryButton} type="button" onClick={onClose}>{t("common.close")}</button></div>
    </> : <form className="space-y-5" onSubmit={submit}>
      <Field label={t("deals.report.reason")}>
        <Select options={dealReportReasons.map((value) => ({ value, label: t(`deals.report.reasons.${value}`) }))} value={reason} onChange={setReason} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.report.details")}>
        <textarea name="details" maxLength={500} rows={3} className={`${ovalInput} resize-y`} disabled={mutation.pending} />
      </Field>
      <HardwareError error={mutation.error} messages={{
        400: { title: t("deals.report.ownTitle"), description: t("deals.report.ownDescription") },
        409: { title: t("deals.report.duplicateTitle"), description: t("deals.report.duplicateDescription") }
      }} />
      <div className="flex flex-wrap justify-end gap-2">
        <button className={ovalButton} type="button" disabled={mutation.pending} onClick={onClose}>{t("common.cancel")}</button>
        <button className={ovalPrimaryButton} disabled={mutation.pending}>{t("deals.report.send")}</button>
      </div>
    </form>}
  </HardwareDialog>;
}
