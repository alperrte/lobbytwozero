"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { lockPageScroll } from "@/shared/lib/ui/scroll-lock";
import { cn } from "@/shared/utils/cn";
import type { FieldIssue } from "../schemas/content.schema";
import { Counter, FieldError, focusRing, inputClass, labelClass } from "./content-ui";

/** Alan hatası metni (sunucu sınırlarıyla aynı sayılar). */
export function useIssueText() {
  const t = useTranslations("Content.editor.issues");
  return (issue: FieldIssue | undefined, values: { max?: number; min?: number } = {}) =>
    issue ? t(issue, { max: values.max ?? 0, min: values.min ?? 0 }) : null;
}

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

function describedBy(id: string, hint: boolean, error: boolean) {
  return [hint ? `${id}-hint` : null, error ? `${id}-error` : null, `${id}-count`].filter(Boolean).join(" ");
}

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

/** Tek satır metin (başlık, kaynak adı). Sayaç sınırın %90'ında duyurulur; sınır aşılırsa yazım engellenmez, hata gösterilir. */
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

type Edit = { text: string; start: number; end: number };
type Tool = "bullet" | "numbered" | "quote";
const TOOLS: ReadonlyArray<{ id: Tool; icon: IconName | "numbered" | "quote" }> = [
  { id: "bullet", icon: "menu" },
  { id: "numbered", icon: "numbered" },
  { id: "quote", icon: "quote" }
];

/** Seçili satırların başına önek ekler (zaten varsa kaldırır). `numbered` ise 1., 2. … sırayla yazılır. */
export function toggleLinePrefix(value: string, start: number, end: number, kind: "bullet" | "numbered"): Edit {
  const lineStart = value.lastIndexOf("\n", start - 1) + 1;
  const nextBreak = value.indexOf("\n", end > start && value[end - 1] === "\n" ? end - 1 : end);
  const lineEnd = nextBreak === -1 ? value.length : nextBreak;
  const lines = value.slice(lineStart, lineEnd).split("\n");
  const pattern = kind === "bullet" ? /^• / : /^\d+\. /;
  const allPrefixed = lines.every((line) => pattern.test(line) || line.trim() === "");
  let number = 0;
  const next = lines.map((line) => {
    if (line.trim() === "") return line;
    const bare = line.replace(/^• /, "").replace(/^\d+\. /, "");
    if (allPrefixed) return bare;
    number += 1;
    return kind === "bullet" ? `• ${bare}` : `${number}. ${bare}`;
  });
  const block = next.join("\n");
  return { text: value.slice(0, lineStart) + block + value.slice(lineEnd), start: lineStart, end: lineStart + block.length };
}

/** Seçimi tırnak içine alır (düz metin alıntı); seçim yoksa imlece boş tırnak koyar. */
export function wrapQuote(value: string, start: number, end: number, open: string, close: string): Edit {
  const selected = value.slice(start, end);
  const text = value.slice(0, start) + open + selected + close + value.slice(end);
  return { text, start: start + open.length, end: start + open.length + selected.length };
}

/**
 * Gövde editörü. Sunucu gövdeyi DÜZ METİN saklar (HTML/Markdown yorumlanmaz); bu yüzden kalın/italik/bağlantı düğmesi yoktur.
 * Araç çubuğu yalnız düz metinde anlamı olan işlemleri yapar: madde ve numaralı liste satırı, tırnaklı alıntı, tam ekran.
 * Tam ekranda odak alan içinde kalır, Esc çıkar.
 */
export function BodyEditor({ id, label, value, onChange, max, required, error, disabled, lang, hint }: FieldProps) {
  const t = useTranslations("Content.editor.body");
  const ref = useRef<HTMLTextAreaElement>(null);
  const [fullscreen, setFullscreen] = useState(false);
  const [pendingSelection, setPendingSelection] = useState<{ start: number; end: number } | null>(null);

  useEffect(() => {
    if (!pendingSelection || !ref.current) return;
    ref.current.focus();
    ref.current.setSelectionRange(pendingSelection.start, pendingSelection.end);
  }, [pendingSelection]);

  useEffect(() => {
    if (!fullscreen) return;
    const release = lockPageScroll();
    ref.current?.focus();
    return release;
  }, [fullscreen]);

  function runTool(tool: Tool) {
    const area = ref.current;
    if (!area || disabled) return;
    const start = area.selectionStart;
    const end = area.selectionEnd;
    const result =
      tool === "quote" ? wrapQuote(value, start, end, t("quoteOpen"), t("quoteClose")) : toggleLinePrefix(value, start, end, tool);
    onChange(result.text);
    setPendingSelection({ start: result.start, end: result.end });
  }

  return (
    <div
      className={cn(fullscreen && "fixed inset-0 z-50 flex flex-col overscroll-contain bg-background p-3 sm:p-6")}
      role={fullscreen ? "dialog" : undefined}
      aria-modal={fullscreen || undefined}
      aria-label={fullscreen ? label : undefined}
      onKeyDown={(event) => {
        if (fullscreen && event.key === "Escape") {
          event.stopPropagation();
          setFullscreen(false);
        }
      }}
    >
      <Label id={id} label={label} required={required} />
      <div className={cn("flex flex-col overflow-hidden rounded-control border border-control-border bg-background has-[textarea:focus-visible]:outline-2 has-[textarea:focus-visible]:outline-offset-2 has-[textarea:focus-visible]:outline-focus", error && "border-primary", fullscreen && "min-h-0 flex-1")}>
        <div role="toolbar" aria-label={t("toolbar")} aria-controls={id} className="flex flex-wrap items-center gap-1 border-b border-border bg-surface-elevated px-1.5 py-1">
          {TOOLS.map((tool) => (
            <button
              key={tool.id}
              type="button"
              title={t(tool.id)}
              aria-label={t(tool.id)}
              disabled={disabled}
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => runTool(tool.id)}
              className={cn("inline-flex size-9 items-center justify-center rounded-control text-text-secondary hover:bg-surface hover:text-text-primary disabled:opacity-50", focusRing)}
            >
              {tool.icon === "numbered" ? (
                <span aria-hidden="true" className="font-display text-xs font-bold">1.</span>
              ) : tool.icon === "quote" ? (
                <span aria-hidden="true" className="font-display text-lg font-bold leading-none">“</span>
              ) : (
                <Icon name={tool.icon} className="size-4" />
              )}
            </button>
          ))}
          <span aria-hidden="true" className="mx-1 h-5 w-px bg-border" />
          <button
            type="button"
            aria-pressed={fullscreen}
            onClick={() => setFullscreen((value) => !value)}
            className={cn("ms-auto inline-flex min-h-9 items-center gap-1.5 rounded-control px-2.5 text-xs font-semibold text-text-secondary hover:bg-surface hover:text-text-primary", focusRing)}
          >
            <Icon name={fullscreen ? "close" : "panelLeftOpen"} className="size-4" />
            {fullscreen ? t("exitFullscreen") : t("fullscreen")}
          </button>
        </div>
        <textarea
          ref={ref}
          id={id}
          lang={lang}
          value={value}
          disabled={disabled}
          rows={fullscreen ? undefined : 14}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy(id, true, !!error)}
          onChange={(event) => onChange(event.target.value)}
          className={cn("w-full resize-y bg-transparent px-3 py-3 text-base leading-7 text-text-primary placeholder:text-text-secondary focus-visible:outline-none disabled:opacity-60", fullscreen && "min-h-0 flex-1 resize-none")}
          placeholder={t("placeholder")}
        />
      </div>
      <p id={`${id}-hint`} className="mt-1.5 text-xs leading-5 text-text-secondary">
        {hint ?? t("hint")}
      </p>
      {error ? <FieldError id={`${id}-error`}>{error}</FieldError> : null}
      <Counter id={`${id}-count`} value={value.length} max={max} />
    </div>
  );
}
