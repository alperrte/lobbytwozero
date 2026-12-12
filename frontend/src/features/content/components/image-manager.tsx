"use client";

import { useId, useState, type DragEvent } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { LIMITS, validateAltText } from "../schemas/content.schema";
import { prepareImages, type ImageRejection, type PendingImage } from "../schemas/image-validation";
import type { ContentImage, ContentLocale } from "../types/content.types";
import { Cover, FieldError, inputClass, useImageAlt } from "./content-ui";

const MB = (LIMITS.imageBytes / (1024 * 1024)).toLocaleString();

/**
 * Görseller (CONT-16): yüklü görseller (alt metniyle; alt metin sonradan değişmez — sil ve yeniden yükle), bekleyen yeni
 * görseller (yüklenirken gönderilecek TR/EN alt metin alanlarıyla) ve dosya seçici / sürükle-bırak. Sınır ve biçim kontrolü
 * yüklemeden önce yapılır; reddedilen her dosya nedeniyle listelenir. Kullanım hakkı uyarısı her zaman görünür.
 */
export function ImageManager({
  title,
  remote,
  pending,
  onAdd,
  onRemoveRemote,
  onRemovePending,
  onAlt,
  disabled = false
}: {
  title: string;
  remote: readonly ContentImage[];
  pending: readonly PendingImage[];
  onAdd: (images: PendingImage[]) => void;
  onRemoveRemote: (imageId: string) => void;
  onRemovePending: (key: string) => void;
  onAlt: (key: string, locale: ContentLocale, value: string) => void;
  disabled?: boolean;
}) {
  const t = useTranslations("Content.images");
  const inputId = useId();
  const alt = useImageAlt();
  const [rejected, setRejected] = useState<ImageRejection[]>([]);
  const [reading, setReading] = useState(false);
  const [dragging, setDragging] = useState(false);
  const total = remote.length + pending.length;
  const full = total >= LIMITS.images;

  async function accept(files: File[]) {
    if (files.length === 0 || disabled) return;
    setReading(true);
    try {
      const result = await prepareImages(files, pending, remote.length);
      setRejected(result.rejected);
      if (result.added.length > 0) onAdd(result.added);
    } finally {
      setReading(false);
    }
  }

  function onDrop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault();
    setDragging(false);
    void accept(Array.from(event.dataTransfer.files));
  }

  return (
    <div className="space-y-4">
      <p className="flex items-start gap-2 rounded-control border border-warning/50 bg-warning/10 px-3 py-2 text-sm leading-6 text-text-primary">
        <Icon name="info" className="mt-1 size-4 shrink-0 text-warning" />
        <span>{t("rights")}</span>
      </p>

      {remote.length > 0 || pending.length > 0 ? (
        <ul className="grid gap-3 sm:grid-cols-2" aria-label={t("listLabel")}>
          {remote.map((image, index) => (
            <li key={image.id} className="overflow-hidden rounded-panel border border-border bg-surface-elevated">
              <div className="relative">
                <Cover src={image.src} alt={alt(image, title)} className="aspect-video w-full" />
                {index === 0 ? <span className="absolute start-2 top-2 rounded-control bg-primary px-2 py-0.5 text-xs font-semibold text-primary-foreground">{t("cover")}</span> : null}
              </div>
              <div className="flex items-start justify-between gap-2 p-3 text-xs text-text-secondary">
                <div className="min-w-0 space-y-1">
                  <p className="wrap-break-word"><span className="font-semibold text-text-primary">TR:</span> {image.altTr || t("noAlt")}</p>
                  <p className="wrap-break-word"><span className="font-semibold text-text-primary">EN:</span> {image.altEn || t("noAlt")}</p>
                  <p>{t("altFixed")}</p>
                </div>
                <button type="button" className={buttonClass("ghost", "sm", "shrink-0")} onClick={() => onRemoveRemote(image.id)} disabled={disabled} aria-label={t("remove", { index: index + 1 })}>
                  <Icon name="trash" className="size-4" />
                </button>
              </div>
            </li>
          ))}
          {pending.map((image, index) => {
            const number = remote.length + index + 1;
            const trIssue = validateAltText(image.altTr);
            const enIssue = validateAltText(image.altEn);
            return (
              <li key={image.key} className="overflow-hidden rounded-panel border border-dashed border-primary/60 bg-surface-elevated">
                <div className="relative">
                  <Cover src={image.url} alt={t("pendingAlt", { index: number })} className="aspect-video w-full" />
                  <span className="absolute start-2 top-2 rounded-control bg-background/90 px-2 py-0.5 text-xs font-semibold text-text-primary">
                    {number === 1 ? t("cover") : t("pending")}
                  </span>
                </div>
                <div className="space-y-2 p-3">
                  <div className="flex items-center justify-between gap-2">
                    <p className="min-w-0 truncate text-xs text-text-secondary">
                      {image.file.name} · {image.width}×{image.height}
                    </p>
                    <button type="button" className={buttonClass("ghost", "sm", "shrink-0")} onClick={() => onRemovePending(image.key)} disabled={disabled} aria-label={t("remove", { index: number })}>
                      <Icon name="trash" className="size-4" />
                    </button>
                  </div>
                  {(["tr", "en"] as const).map((locale) => {
                    const id = `${image.key}-alt-${locale}`;
                    const issue = locale === "tr" ? trIssue : enIssue;
                    return (
                      <div key={locale}>
                        <label htmlFor={id} className="mb-1 block text-xs font-medium text-text-primary">
                          {t(locale === "tr" ? "altTr" : "altEn", { index: number })}
                        </label>
                        <input
                          id={id}
                          type="text"
                          lang={locale}
                          value={locale === "tr" ? image.altTr : image.altEn}
                          disabled={disabled}
                          aria-invalid={issue ? true : undefined}
                          aria-describedby={issue ? `${id}-error` : undefined}
                          onChange={(event) => onAlt(image.key, locale, event.target.value)}
                          className={cn(inputClass, "min-h-10 text-xs")}
                        />
                        {issue ? <FieldError id={`${id}-error`}>{t(`altIssue.${issue}`, { max: LIMITS.altText })}</FieldError> : null}
                      </div>
                    );
                  })}
                </div>
              </li>
            );
          })}
        </ul>
      ) : null}

      <div
        onDragOver={(event) => {
          if (full || disabled) return;
          event.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={onDrop}
        className={cn(
          "flex flex-col items-center gap-3 rounded-panel border-2 border-dashed px-4 py-6 text-center transition-colors",
          dragging ? "border-primary bg-primary/5" : "border-border"
        )}
      >
        <Icon name="image" className="size-7 text-text-secondary" />
        <p className="text-sm text-text-secondary">{t("rules", { count: LIMITS.images, size: MB, side: LIMITS.imageSide })}</p>
        <p className="text-xs font-semibold text-text-primary" aria-live="polite">
          {t("used", { count: total, max: LIMITS.images })}
        </p>
        <input
          id={inputId}
          type="file"
          accept="image/jpeg,image/png"
          multiple
          className="peer sr-only"
          disabled={disabled || full || reading}
          onChange={(event) => {
            const files = Array.from(event.target.files ?? []);
            event.target.value = "";
            void accept(files);
          }}
        />
        <label
          htmlFor={inputId}
          aria-disabled={disabled || full || reading || undefined}
          className={cn(buttonClass("secondary", "md"), "cursor-pointer peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-focus aria-disabled:cursor-not-allowed aria-disabled:opacity-50")}
        >
          <Icon name="plus" className="size-4" />
          {reading ? t("reading") : full ? t("full") : t("choose")}
        </label>
      </div>

      {rejected.length > 0 ? (
        <div role="alert" className="rounded-control border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary">
          <p className="font-semibold">{t("rejectedTitle")}</p>
          <ul className="mt-1 list-disc space-y-0.5 ps-5">
            {rejected.map((item, index) => (
              <li key={`${item.name}-${index}`} className="wrap-break-word">
                {t(`reject.${item.reason}`, { name: item.name, size: MB, max: LIMITS.images, side: LIMITS.imageSide })}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}
