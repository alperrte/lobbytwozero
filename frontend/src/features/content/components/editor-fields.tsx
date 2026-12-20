"use client";

import type { ReactNode } from "react";
import { useTranslations } from "next-intl";
import { cn } from "@/shared/utils/cn";
import type { FieldIssue } from "../schemas/content.schema";
import { Counter, FieldError, focusRing, inputClass, labelClass } from "./content-ui";

/** Alan hatası metni (`Content.editor.issues.*`); `max`/`min` sayıları sunucu sınırlarıyla aynıdır ve mesaja yerleştirilir. */
export function useIssueText() {
  const t = useTranslations("Content.editor.issues");
  return (issue: FieldIssue | undefined, values: { max?: number; min?: number } = {}) =>
    issue ? t(issue, { max: values.max ?? 0, min: values.min ?? 0 }) : null;
}

// Üç alan türünün ortak özellikleri; `max` yalnız sayaç içindir (yazımı engellemez, hata `error` ile gelir).
type FieldProps = {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  max: number;
  required?: boolean;
  optional?: boolean;
  hint?: ReactNode;
  error?: string | null;
  disabled?: boolean;
  placeholder?: string;
  lang?: string;
  /** Yalnız tek satır alan: bağlantı için `url` (mobil klavye ve doğrulama ipucu). */
  type?: "text" | "url";
};

/** Alanın `aria-describedby` listesi: ipucu, hata ve sayaç; hangi öğeler çiziliyorsa yalnız onlara bağlanır. */
function describedBy(id: string, hint: boolean, error: boolean) {
  return [hint ? `${id}-hint` : null, error ? `${id}-error` : null, `${id}-count`].filter(Boolean).join(" ");
}

/** Etiket: zorunlu alanda görsel yıldız (ekran okuyucuya `aria-required` ile söylenir), isteğe bağlıda "(isteğe bağlı)" notu. */
function Label({ id, label, required, optional }: { id: string; label: string; required?: boolean; optional?: boolean }) {
  const t = useTranslations("Content.editor");
  return (
    <label htmlFor={id} className={labelClass}>
      {label}
      {required ? (
        <span aria-hidden="true" className="text-brand-text">
          *
        </span>
      ) : null}
      {optional ? <span className="text-xs font-normal text-text-secondary">({t("optional")})</span> : null}
    </label>
  );
}

/** Tek satır metin (başlık, kaynak adı, bağlantı). Sayaç sınırın %90'ında duyurulur; sınır aşılırsa yazım engellenmez, hata gösterilir. */
export function TextField({ id, label, value, onChange, max, required, optional, hint, error, disabled, placeholder, lang, type = "text" }: FieldProps) {
  return (
    <div>
      <Label id={id} label={label} required={required} optional={optional} />
      <input
        id={id}
        name={id}
        type={type}
        inputMode={type === "url" ? "url" : undefined}
        autoComplete="off"
        spellCheck={type === "url" ? false : undefined}
        lang={lang}
        value={value}
        disabled={disabled}
        placeholder={placeholder}
        required={required}
        aria-required={required || undefined}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(id, !!hint, !!error)}
        onChange={(event) => onChange(event.target.value)}
        className={cn(inputClass, "min-h-11")}
      />
      {hint ? (
        <p id={`${id}-hint`} className="mt-1.5 text-xs leading-5 text-text-secondary">
          {hint}
        </p>
      ) : null}
      {error ? <FieldError id={`${id}-error`}>{error}</FieldError> : null}
      <Counter id={`${id}-count`} value={value.length} max={max} />
    </div>
  );
}

/** Çok satırlı düz metin (özet). */
export function TextAreaField({ id, label, value, onChange, max, required, optional, hint, error, disabled, placeholder, lang, rows = 3 }: FieldProps & { rows?: number }) {
  return (
    <div>
      <Label id={id} label={label} required={required} optional={optional} />
      <textarea
        id={id}
        name={id}
        autoComplete="off"
        lang={lang}
        rows={rows}
        value={value}
        disabled={disabled}
        placeholder={placeholder}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(id, !!hint, !!error)}
        onChange={(event) => onChange(event.target.value)}
        className={cn(inputClass, "resize-y leading-6")}
      />
      {hint ? (
        <p id={`${id}-hint`} className="mt-1.5 text-xs leading-5 text-text-secondary">
          {hint}
        </p>
      ) : null}
      {error ? <FieldError id={`${id}-error`}>{error}</FieldError> : null}
      <Counter id={`${id}-count`} value={value.length} max={max} />
    </div>
  );
}


/** Haber metni kutusu: `inputClass` ile aynı kenar/zemin/odak, daha geniş iç boşluk ve okuma satır yüksekliği (çakışan sınıf yok). */
const bodyAreaClass = `min-h-44 w-full min-w-0 resize-y rounded-2xl border border-control-border bg-background px-3.5 py-2.5 text-sm leading-6 text-text-primary placeholder:text-text-secondary disabled:opacity-60 aria-invalid:border-primary ${focusRing}`;

/**
 * Haber metni alanı. Topluluk "Gönderi oluştur" ekranındaki metin alanıyla aynı görsel yapı (etiket, tek oval metin kutusu,
 * altında ipucu + doluluk çubuğu + sayaç); Community bileşeni kullanılmaz ve değiştirilmez. Sunucu gövdeyi DÜZ METİN saklar
 * (HTML/Markdown yorumlanmaz); bu yüzden biçimlendirme araç çubuğu yoktur. İpucu yayın kuralını anlatır (görsel varsa alt
 * sınır yok, yoksa en az `publishBodyMin`).
 */
/** Doluluk çubuğu ve sayaç bu orandan (yüzde) sonra uyarı rengine geçer. */
const NEAR_LIMIT_PERCENT = 90;

export function NewsBodyField({
  id,
  label,
  value,
  onChange,
  max,
  required,
  hint,
  error,
  disabled,
  lang,
  placeholder
}: FieldProps) {
  const length = value.length;
  // Çubuk sınırı aşınca %100'de durur; aşım sayaçta ve hata metninde görünür.
  const percent = Math.min(100, Math.round((length / max) * 100));
  const nearLimit = percent >= NEAR_LIMIT_PERCENT;
  return (
    <div>
      <Label id={id} label={label} required={required} />
      <textarea
        id={id}
        name={id}
        lang={lang}
        rows={10}
        value={value}
        disabled={disabled}
        placeholder={placeholder}
        aria-required={required || undefined}
        aria-invalid={error ? true : undefined}
        aria-describedby={`${id}-count${error ? ` ${id}-error` : ""}`}
        onChange={(event) => onChange(event.target.value)}
        className={bodyAreaClass}
      />
      <div id={`${id}-count`} className="mt-2 flex items-center gap-3 text-xs text-text-secondary">
        <span className="min-w-0 flex-1 leading-5">{hint}</span>
        <span aria-hidden="true" className="h-1 w-20 shrink-0 overflow-hidden rounded-full bg-border">
          <span className={cn("block h-full rounded-full", nearLimit ? "bg-warning" : "bg-primary")} style={{ width: `${percent}%` }} />
        </span>
        <span className={cn("tabular-nums", nearLimit && "font-semibold text-text-primary", length > max && "text-brand-text")}>
          {length}/{max}
        </span>
      </div>
      {error ? <FieldError id={`${id}-error`}>{error}</FieldError> : null}
    </div>
  );
}
