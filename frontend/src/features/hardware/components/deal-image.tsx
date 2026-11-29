"use client";
import { useEffect, useRef, useState, type ComponentProps, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { dealCategoryIcon } from "../services/deal-category";
import { dealImageUrl, readDealImage } from "../services/hardware-api";
import type { DealPost } from "../types/hardware";

type Props = {
  post: Pick<DealPost, "id" | "category" | "title" | "image">;
  /** Kaydedilmemiş yerel önizleme (blob URL); verilirse sunucu görseli yerine bu gösterilir. */
  previewSrc?: string;
  /** `contain`: görsel kırpılmadan gösterilir (varsayılan). */
  className?: string;
  priority?: boolean;
};

type ImageAssetProps = Omit<ComponentProps<"img">, "src" | "onError"> & {
  src: string;
  existing?: Pick<DealPost, "id" | "image">;
  fallback: ReactNode;
};

/** İlk yükleme tarayıcıya bırakılır. Hata olursa çerez yenilemeyi destekleyen API istemcisi bir kez devreye girer. */
export function DealImageAsset({ src, existing, fallback, alt, ...props }: ImageAssetProps) {
  const retry = useRef<AbortController>(null);
  const [recovered, setRecovered] = useState<string>();
  const [failed, setFailed] = useState(false);
  useEffect(() => () => { retry.current?.abort(); }, []);
  useEffect(() => () => { if (recovered) URL.revokeObjectURL(recovered); }, [recovered]);

  async function recover() {
    if (!existing?.image || recovered) { setFailed(true); return; }
    if (retry.current) return;
    const controller = new AbortController();
    retry.current = controller;
    try {
      const blob = await readDealImage(existing.id, existing.image.version, controller.signal);
      if (!controller.signal.aborted) setRecovered(URL.createObjectURL(blob));
    } catch {
      if (!controller.signal.aborted) setFailed(true);
    }
  }

  if (failed) return fallback;
  // eslint-disable-next-line @next/next/no-img-element -- çerezli gateway görseli veya yerel dosya önizlemesi
  return <img {...props} alt={alt} src={recovered ?? src} onError={() => void recover()} />;
}

/** Kampanya görseli sabit 16:10 alanda kırpılmadan gösterilir. */
export function DealImage({ post, previewSrc, className = "", priority = false }: Props) {
  const t = useTranslations("Hardware");
  const src = previewSrc ?? dealImageUrl(post);
  const placeholder = <div className="flex size-full flex-col items-center justify-center gap-2 text-text-secondary" role="img" aria-label={src ? t("deals.image.failed") : t("deals.image.none")}>
    <Icon name={dealCategoryIcon[post.category]} className="size-10" />
    {src ? <span className="px-3 text-center text-xs">{t("deals.image.failed")}</span> : null}
  </div>;
  return <div className={`relative aspect-[16/10] w-full overflow-hidden bg-surface-elevated ${className}`}>
    {src ? <DealImageAsset key={src} src={src} existing={previewSrc ? undefined : post} fallback={placeholder}
      alt={post.title} width={post.image?.width} height={post.image?.height} loading={priority ? "eager" : "lazy"} decoding="async"
      className="size-full object-contain" /> : placeholder}
  </div>;
}
