"use client";
import { useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { Select } from "@/shared/components/ui/select";
import { useHardwareMutation } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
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

/** Gönderi oluşturma/düzenleme penceresi. Fiyat ve bağlantı kullanıcı beyanıdır; sunucu bağlantıyı asla çağırmaz. */
export function DealPostForm({ post, onClose, onSaved }: { post?: DealPost; onClose: () => void; onSaved: () => void }) {
  const t = useTranslations("Hardware");
  const mutation = useHardwareMutation(onSaved);
  const [category, setCategory] = useState<DealCategory>(post?.category ?? "OTHER");
  const [currency, setCurrency] = useState<DealCurrency>(post?.currency ?? "TRY");
  const [formError, setFormError] = useState<string>();
  const initialEndsAt = toLocalInput(post?.endsAt);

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
    if (response) onClose();
  }

  return <HardwareDialog title={t(post ? "deals.form.editTitle" : "deals.form.createTitle")} onClose={onClose} busy={mutation.pending} wide>
    <form className="space-y-5" onSubmit={submit}>
      <Field label={t("deals.form.category")}>
        <Select options={dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))} value={category} onChange={(value) => setCategory(value as DealCategory)} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.form.title")}>
        <input required name="title" minLength={3} maxLength={160} defaultValue={post?.title} className={ovalInput} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.form.body")} hint={t("deals.form.bodyHint")}>
        <textarea required name="body" minLength={10} maxLength={5000} rows={6} defaultValue={post?.body} className={`${ovalInput} resize-y`} disabled={mutation.pending} />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label={t("deals.form.sourceName")}>
          <input name="sourceName" maxLength={80} defaultValue={post?.sourceName ?? ""} className={ovalInput} disabled={mutation.pending} />
        </Field>
        <Field label={t("deals.form.sourceUrl")} hint={t("deals.form.sourceUrlHint")}>
          <input name="sourceUrl" type="url" inputMode="url" maxLength={2048} placeholder="https://" defaultValue={post?.sourceUrl ?? ""} className={ovalInput} disabled={mutation.pending} />
        </Field>
      </div>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field label={t("deals.form.oldPrice")}>
          <input name="oldPrice" inputMode="decimal" defaultValue={post?.oldPrice ?? ""} className={ovalInput} disabled={mutation.pending} />
        </Field>
        <Field label={t("deals.form.newPrice")}>
          <input name="newPrice" inputMode="decimal" defaultValue={post?.newPrice ?? ""} className={ovalInput} disabled={mutation.pending} />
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
      <div className="flex flex-wrap justify-end gap-2">
        <button className={ovalButton} type="button" disabled={mutation.pending} onClick={onClose}>{t("common.cancel")}</button>
        <button className={ovalPrimaryButton} disabled={mutation.pending}>{t(mutation.pending ? "common.saving" : post ? "common.save" : "deals.form.publish")}</button>
      </div>
    </form>
  </HardwareDialog>;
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
