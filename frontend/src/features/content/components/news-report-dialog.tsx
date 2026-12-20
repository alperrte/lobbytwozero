"use client";

import { useId, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { statusOf } from "../services/content-errors";
import { ActionError, FieldError, inputClass, roundedScope } from "./content-ui";

/** content-service `ReportReason` değerleri (sunucu listesiyle aynı sıra). */
export const NEWS_REPORT_REASONS = [
  "SPAM",
  "HARASSMENT",
  "HATE_SPEECH",
  "SEXUAL_CONTENT",
  "VIOLENCE",
  "ILLEGAL_CONTENT",
  "MISINFORMATION",
  "OTHER"
] as const;
type NewsReportReason = (typeof NEWS_REPORT_REASONS)[number];

/** Rapor açıklamasının en çok karakteri (kırpılmış uzunluk). */
const DETAIL_MAX = 500;
// Oval eylem düğmeleri.
const pill = (variant: "primary" | "secondary") => cn(buttonClass(variant, "md"), "h-11 rounded-full px-5");

/**
 * Haber ve haber yorumu raporu (content-service rapor uçları). Topluluk rapor diyaloğundan bağımsızdır: Community bileşenleri
 * kullanılmaz ve değiştirilmez. Gerekçe zorunlu, açıklama isteğe bağlı (≤500). Aynı hedef bir kez raporlanır (409) ve kendi
 * içeriğin raporlanamaz (422); bu durumlar ayrı mesajla gösterilir. Başarı yalnız sunucu 201 döndüğünde yazılır.
 */
export function NewsReportDialog({
  open,
  title,
  send,
  onClose
}: {
  open: boolean;
  title: string;
  send: (reason: NewsReportReason, detail: string) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useTranslations("Content.report");
  if (!open) return null;
  return (
    <ModalDialog title={title} onClose={onClose} closeLabel={t("close")}>
      <ReportForm send={send} onClose={onClose} />
    </ModalDialog>
  );
}

/**
 * Rapor formu: gerekçe seçimi zorunlu, açıklama isteğe bağlı. Doğrulama hata alanları ilk gönderim denemesinden sonra görünür.
 * Başarı yalnız sunucu başarılı döndüğünde (`submitted`) gösterilir; 409 (zaten raporlandı) ve 422 (kendi içeriğin) ayrı mesaj alır.
 */
function ReportForm({ send, onClose }: { send: (reason: NewsReportReason, detail: string) => Promise<unknown>; onClose: () => void }) {
  const t = useTranslations("Content.report");
  const formId = useId();
  const [reason, setReason] = useState<NewsReportReason | "">("");
  const [detail, setDetail] = useState("");
  const [touched, setTouched] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const action = useAction(send);

  // Doğrulama: gerekçe seçilmeli, açıklama kırpılmış hâliyle sınırı aşmamalı.
  const reasonMissing = reason === "";
  const detailTooLong = detail.trim().length > DETAIL_MAX;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (reasonMissing || detailTooLong) return;
    const result = await action.run(reason, detail.trim());
    if (result.ok) setSubmitted(true);
  }

  if (submitted) {
    return (
      <div className={roundedScope}>
        <p role="status" className="text-sm leading-6 text-text-primary">
          {t("done")}
        </p>
        <div className="mt-5 flex justify-end">
          <button type="button" className={pill("secondary")} onClick={onClose}>
            {t("close")}
          </button>
        </div>
      </div>
    );
  }

  // Sunucunun özel durumları genel hata yerine kendi mesajıyla anlatılır.
  const status = statusOf(action.error);
  const specific = status === 409 ? t("already") : status === 422 ? t("own") : null;

  return (
    <form onSubmit={submit} noValidate className={cn(roundedScope, "space-y-4")}>
      <fieldset aria-describedby={touched && reasonMissing ? `${formId}-reason-error` : undefined}>
        <legend className="mb-2 text-sm font-medium text-text-primary">{t("reason")}</legend>
        <div className="grid gap-1.5">
          {NEWS_REPORT_REASONS.map((value) => (
            <label
              key={value}
              className="flex min-h-11 cursor-pointer items-center gap-3 rounded-full border border-border px-4 text-sm text-text-primary has-[:checked]:border-primary has-[:checked]:bg-primary/10 has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-focus"
            >
              <input
                type="radio"
                name={`${formId}-reason`}
                value={value}
                checked={reason === value}
                onChange={() => setReason(value)}
                className="size-4 accent-primary"
              />
              {t(`reasons.${value}`)}
            </label>
          ))}
        </div>
        {touched && reasonMissing ? <FieldError id={`${formId}-reason-error`}>{t("reasonRequired")}</FieldError> : null}
      </fieldset>

      <div>
        <label htmlFor={`${formId}-detail`} className="mb-1.5 block text-sm font-medium text-text-primary">
          {t("detail")} <span className="font-normal text-text-secondary">({t("optional")})</span>
        </label>
        <textarea
          id={`${formId}-detail`}
          rows={3}
          value={detail}
          onChange={(event) => setDetail(event.target.value)}
          aria-invalid={touched && detailTooLong ? true : undefined}
          aria-describedby={`${formId}-detail-count${touched && detailTooLong ? ` ${formId}-detail-error` : ""}`}
          className={cn(inputClass, "resize-y leading-6")}
        />
        <p id={`${formId}-detail-count`} className="mt-1 text-end text-xs tabular-nums text-text-secondary">
          {detail.trim().length}/{DETAIL_MAX}
        </p>
        {touched && detailTooLong ? <FieldError id={`${formId}-detail-error`}>{t("detailTooLong", { max: DETAIL_MAX })}</FieldError> : null}
      </div>

      {specific ? (
        <p role="alert" className="rounded-xl border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary">
          {specific}
        </p>
      ) : (
        <ActionError error={action.error} operation="save" className="rounded-xl" />
      )}

      <div className="flex flex-wrap justify-end gap-3">
        <button type="button" className={pill("secondary")} onClick={onClose} disabled={action.pending}>
          {t("cancel")}
        </button>
        <button type="submit" className={pill("primary")} disabled={action.pending}>
          {action.pending ? t("sending") : t("submit")}
        </button>
      </div>
    </form>
  );
}
