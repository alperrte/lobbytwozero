"use client";

import { useId, useState, type DragEvent } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { LIMITS } from "../schemas/content.schema";
import { prepareImages, type ImageRejection, type PendingImage } from "../schemas/image-validation";
import type { ContentImage } from "../types/content.types";
import { Cover, useImageAlt } from "./content-ui";

// Görsel sınırı mesajlarda megabayt olarak yazılır.
const MB = (LIMITS.imageBytes / (1024 * 1024)).toLocaleString();

/** Görsel kartı (haber ve resmî duyuru için aynı): önizleme, ilk görselde kapak rozeti, altında yalnız kaldırma düğmesi. */
function ImageCard({ src, alt, cover, coverLabel, removeLabel, disabled, onRemove }: { src: string; alt: string; cover: boolean; coverLabel: string; removeLabel: string; disabled: boolean; onRemove: () => void }) {
  return (
    <li className="overflow-hidden rounded-panel border border-border bg-surface-elevated">
      <div className="relative">
        <Cover src={src} alt={alt} className="aspect-video w-full" />
        {cover ? <span className="absolute start-2 top-2 rounded-full bg-primary px-2.5 py-0.5 text-xs font-semibold text-primary-foreground">{coverLabel}</span> : null}
      </div>
      <div className="flex justify-end p-2">
        <button type="button" className={buttonClass("ghost", "sm", "min-h-10 shrink-0 rounded-full")} onClick={onRemove} disabled={disabled} aria-label={removeLabel}>
          <Icon name="trash" className="size-4" />
        </button>
      </div>
    </li>
  );
}

/**
 * Görseller (CONT-16): Haber Paylaş ve resmî duyuru ekranlarında aynı tasarım. Kesikli oval seçim alanında sınır metni
 * (en çok 6 görsel · JPG/PNG · dosya başına 2 MB · kenar 6000 px) ve `n / 6` sayacı her zaman görünür; altı görsele
 * ulaşınca seçim ve sürükle-bırak kapanır. Kartlarda dosya adı ya da teknik bilgi yoktur: önizleme, kapak rozeti (ilk görsel)
 * ve kaldırma düğmesi. Sınır ve biçim kontrolü yüklemeden önce yapılır (sunucu `ContentImage` sınırlarıyla birebir);
 * reddedilen dosyalar nedeniyle listelenir. Arayüzde alt metin alanı yoktur (API hattı `altTr`/`altEn` alanlarını taşımaya devam
 * eder); alt metin yoksa görselin erişilebilir adı haber başlığından türetilir. Dosyalar bu bileşende yüklenmez: seçilenler
 * `onAdd` ile editör taslağına eklenir ve kayıtta gönderilir.
 * `hideRights`: kullanım hakkı uyarısını gizler (resmî duyuru); seçim alanı ve kartlar değişmez.
 */
export function ImageManager({
  title,
  remote,
  pending,
  onAdd,
  onRemoveRemote,
  onRemovePending,
  hideRights = false,
  disabled = false
}: {
  title: string;
  remote: readonly ContentImage[];
  pending: readonly PendingImage[];
  onAdd: (images: PendingImage[]) => void;
  onRemoveRemote: (imageId: string) => void;
  onRemovePending: (key: string) => void;
  hideRights?: boolean;
  disabled?: boolean;
}) {
  const t = useTranslations("Content.images");
  const inputId = useId();
  const alt = useImageAlt();
  // `rejected`: son seçimde elenen dosyalar ve nedenleri; `reading`: dosyalar çözülürken seçim kilitli; `dragging`: bırakma alanı vurgusu.
  const [rejected, setRejected] = useState<ImageRejection[]>([]);
  const [reading, setReading] = useState(false);
  const [dragging, setDragging] = useState(false);
  const total = remote.length + pending.length;
  const full = total >= LIMITS.images;
  // Kayıt sürerken, sınır dolunca ve dosyalar okunurken yeni görsel eklenemez.
  const blocked = disabled || full || reading;

  /** Seçilen/bırakılan dosyaları doğrular; geçerlileri `onAdd` ile iletir, reddedilenleri nedeniyle listeler. */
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

  /** Sürükle-bırak: varsayılan tarayıcı davranışı (dosyayı açma) engellenir; kilitliyken bırakılan dosyalar yok sayılır. */
  function onDrop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault();
    setDragging(false);
    if (blocked) return;
    void accept(Array.from(event.dataTransfer.files));
  }

  return (
    <div className="space-y-4">
      {!hideRights ? (
        <p className="flex items-start gap-2 rounded-control border border-warning/50 bg-warning/10 px-3 py-2 text-sm leading-6 text-text-primary">
          <Icon name="info" className="mt-1 size-4 shrink-0 text-warning" />
          <span>{t("rights")}</span>
        </p>
      ) : null}

      {total > 0 ? (
        <ul className="grid gap-3 sm:grid-cols-2" aria-label={t("listLabel")}>
          {remote.map((image, index) => (
            <ImageCard
              key={image.id}
              src={image.src}
              alt={alt(image, title)}
              cover={index === 0}
              coverLabel={t("cover")}
              removeLabel={t("remove", { index: index + 1 })}
              disabled={disabled}
              onRemove={() => onRemoveRemote(image.id)}
            />
          ))}
          {pending.map((image, index) => {
            const number = remote.length + index + 1;
            return (
              <ImageCard
                key={image.key}
                src={image.url}
                alt={t("pendingAlt", { index: number })}
                cover={number === 1}
                coverLabel={t("cover")}
                removeLabel={t("remove", { index: number })}
                disabled={disabled}
                onRemove={() => onRemovePending(image.key)}
              />
            );
          })}
        </ul>
      ) : null}

      <div
        onDragOver={(event) => {
          if (blocked) return;
          event.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={onDrop}
        className={cn(
          "flex flex-col items-center gap-3 rounded-2xl border-2 border-dashed px-4 py-7 text-center transition-colors",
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
          disabled={blocked}
          onChange={(event) => {
            const files = Array.from(event.target.files ?? []);
            event.target.value = "";
            void accept(files);
          }}
        />
        <label
          htmlFor={inputId}
          aria-disabled={blocked || undefined}
          className={cn(buttonClass("secondary", "md"), "cursor-pointer rounded-full peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-focus aria-disabled:cursor-not-allowed aria-disabled:opacity-50")}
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
