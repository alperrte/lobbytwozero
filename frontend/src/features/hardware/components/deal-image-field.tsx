"use client";
import { useEffect, useMemo, useRef, useState, type DragEvent } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { DEAL_IMAGE_ACCEPT, DEAL_IMAGE_MAX_BYTES } from "../services/deal-image";
import type { DealPost } from "../types/hardware";
import { DealImageAsset } from "./deal-image";
import { ovalButton } from "./hardware-ui";

/** Seçilen dosya için yerel önizleme adresi; dosya değişince ya da bileşen kalkınca serbest bırakılır. */
export function useObjectUrl(file: File | undefined): string | undefined {
  const url = useMemo(() => (file ? URL.createObjectURL(file) : undefined), [file]);
  useEffect(() => () => { if (url) URL.revokeObjectURL(url); }, [url]);
  return url;
}

type Props = {
  /** Yerelde seçilmiş (henüz yüklenmemiş) görsel adresi ya da sunucudaki mevcut görselin adresi. */
  previewSrc: string | undefined;
  existing?: Pick<DealPost, "id" | "image">;
  pendingName?: string;
  error?: string;
  status?: string;
  disabled?: boolean;
  onPick: (file: File) => void;
  onRemove: () => void;
};

/** Görsel alanı: dosya seç, sürükle-bırak, önizleme, değiştir, kaldır. Görsel isteğe bağlıdır; tür/boyut bilgisi görünür. */
export function DealImageField({ previewSrc, existing, pendingName, error, status, disabled = false, onPick, onRemove }: Props) {
  const t = useTranslations("Hardware");
  const inputRef = useRef<HTMLInputElement>(null);
  const [over, setOver] = useState(false);
  const megabytes = DEAL_IMAGE_MAX_BYTES / (1024 * 1024);
  function pick(files: FileList | null) {
    const file = files?.[0];
    if (file) onPick(file);
    if (inputRef.current) inputRef.current.value = "";
  }
  function drop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault();
    setOver(false);
    if (!disabled) pick(event.dataTransfer.files);
  }
  return <div className="space-y-3">
    <input ref={inputRef} id="deal-image-input" type="file" accept={DEAL_IMAGE_ACCEPT} className="sr-only" disabled={disabled}
      aria-describedby="deal-image-help" onChange={(event) => pick(event.target.files)} />
    <div className={`flex flex-col items-center gap-3 rounded-panel border border-dashed p-4 text-center transition-colors ${over ? "border-primary bg-surface-elevated" : "border-control-border bg-surface"}`}
      onDragOver={(event) => { event.preventDefault(); if (!disabled) setOver(true); }} onDragLeave={() => setOver(false)} onDrop={drop} data-testid="deal-image-dropzone">
      {previewSrc
        ? <DealImageAsset key={previewSrc} src={previewSrc} existing={existing} alt={t("deals.image.previewAlt")}
          className="max-h-48 w-full rounded-control object-contain" fallback={<p className="text-sm text-text-secondary">{t("deals.image.failed")}</p>} />
        : <Icon name="image" className="size-10 text-text-secondary" />}
      <p className="text-sm">{previewSrc ? pendingName ?? t("deals.image.current") : t("deals.image.drop")}</p>
      <div className="flex flex-wrap justify-center gap-2">
        <label htmlFor="deal-image-input" className={`${ovalButton} cursor-pointer ${disabled ? "pointer-events-none opacity-60" : ""}`}>
          <Icon name="image" className="size-4" />{t(previewSrc ? "deals.image.replace" : "deals.image.select")}
        </label>
        {previewSrc ? <button type="button" className={ovalButton} disabled={disabled} onClick={onRemove}><Icon name="trash" className="size-4" />{t("deals.image.remove")}</button> : null}
      </div>
      <p id="deal-image-help" className="text-xs text-text-secondary">{t("deals.image.help", { size: megabytes })}</p>
    </div>
    {status ? <p role="status" className="text-sm text-text-secondary">{status}</p> : null}
    {error ? <p role="alert" className="text-sm text-warning">{error}</p> : null}
  </div>;
}
