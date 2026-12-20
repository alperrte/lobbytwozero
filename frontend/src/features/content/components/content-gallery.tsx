"use client";

import { useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import type { ContentLocale } from "../types/content.types";
import { Cover } from "./content-ui";

/** Galeri öğesi: `alt` erişilebilir ad, `caption` varsa görselin altında görünen (ekran okuyucudan gizli) açıklamadır. */
export type GalleryImage = { key: string; src: string; alt: string; caption?: { text: string; lang: ContentLocale } | null };

/** Yatay sürükleme bu eşiği geçerse (px) bir sonraki/önceki görsele geçilir; dikey kaydırma sayfayı kaydırmaya devam eder. */
const SWIPE_THRESHOLD = 40;

const arrow =
  "absolute top-1/2 z-10 inline-flex size-10 -translate-y-1/2 items-center justify-center rounded-full border border-border bg-background/90 text-text-primary shadow-float transition-colors hover:border-primary hover:text-brand-text disabled:pointer-events-none disabled:opacity-35 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/**
 * İçerik görselleri (Community medya carousel'iyle aynı ilkeler): aynı anda yalnız etkin görsel; küçük önizleme şeridi yoktur.
 * Görsel kırpılmaz ve esnetilmez (`object-contain`, sabit 16:9 çerçeve; fotoğraf değişince sayfa zıplamaz). Birden çok görsel
 * varsa sağ/sol oklar, sade "1/3" sayacı, altında etkin görsel noktaları, ←/→/Home/End tuşları (çerçeve odaklanabilir) ve
 * dokunmatik kaydırma; tek görselde ok, sayaç ve nokta çizilmez. Otomatik geçiş yoktur. Konum ekran okuyucuya duyurulur.
 *
 * Görselin yazarın girdiği metni varsa görselin hemen altında gösterilir ve görsel değişince onunla değişir; metin yoksa açıklama
 * alanı çizilmez. Aynı metin `alt` olduğu için görünür açıklama ekran okuyucudan gizlenir (iki kez okunmaz).
 */
export function ContentGallery({ images, label }: { images: readonly GalleryImage[]; label: string }) {
  const t = useTranslations("Content.gallery");
  const [index, setIndex] = useState(0);
  // Dokunmatik kaydırmanın başlangıç noktası (fare ile sürükleme kaydırma sayılmaz).
  const swipeStart = useRef<{ x: number; y: number } | null>(null);
  const count = images.length;
  // Görsel sayısı azaldığında (silinen görsel) etkin konum son görsele çekilir; state'i efektle düzeltmeye gerek kalmaz.
  const active = Math.min(index, Math.max(count - 1, 0));
  const current = images[active];
  if (!current) return null;
  const multiple = count > 1;

  /** Etkin görseli sınırlar içinde değiştirir (başta/sonda taşmaz). */
  function go(next: number) {
    setIndex(Math.min(Math.max(next, 0), count - 1));
  }

  // ←/→ bir görsel, Home/End ilk/son görsel; diğer tuşlar sayfaya bırakılır.
  function onKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    const keys: Record<string, number> = { ArrowLeft: active - 1, ArrowRight: active + 1, Home: 0, End: count - 1 };
    if (!(event.key in keys)) return;
    event.preventDefault();
    go(keys[event.key] as number);
  }

  function onPointerDown(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType === "mouse") return;
    swipeStart.current = { x: event.clientX, y: event.clientY };
  }

  // Yatay hareket eşiği aşarsa ve dikeyden büyükse görsel değişir; dikey hareket sayfa kaydırmasıdır.
  function onPointerUp(event: PointerEvent<HTMLDivElement>) {
    const start = swipeStart.current;
    swipeStart.current = null;
    if (!start) return;
    const dx = event.clientX - start.x;
    const dy = event.clientY - start.y;
    if (Math.abs(dx) < SWIPE_THRESHOLD || Math.abs(dx) < Math.abs(dy)) return;
    go(dx < 0 ? active + 1 : active - 1);
  }

  return (
    <section aria-roledescription={t("roleDescription")} aria-label={label}>
      <div className="relative">
        <div
          role="group"
          aria-roledescription={t("slide")}
          aria-label={t("position", { current: active + 1, total: count })}
          tabIndex={multiple ? 0 : undefined}
          onKeyDown={multiple ? onKeyDown : undefined}
          onPointerDown={multiple ? onPointerDown : undefined}
          onPointerUp={multiple ? onPointerUp : undefined}
          onPointerCancel={() => (swipeStart.current = null)}
          className="touch-pan-y overflow-hidden rounded-panel border border-border bg-surface-elevated focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
        >
          {/* `key` görsel değişince `<img>` öğesini yeniden kurar (her görsel kendi yükleme durumuyla başlar). */}
          <Cover key={current.key} src={current.src} alt={current.alt} eager={active === 0} fit="contain" className="aspect-video w-full" />
        </div>
        {multiple ? (
          <>
            <span
              aria-hidden="true"
              className="pointer-events-none absolute end-3 top-3 z-10 rounded-control border border-border bg-background/90 px-2 py-0.5 font-display text-xs font-semibold tabular-nums text-text-primary"
            >
              {active + 1}/{count}
            </span>
            <button type="button" className={cn(arrow, "start-3")} onClick={() => go(active - 1)} disabled={active === 0} aria-label={t("previous")}>
              <Icon name="chevron" className="size-5 rotate-90" />
            </button>
            <button type="button" className={cn(arrow, "end-3")} onClick={() => go(active + 1)} disabled={active === count - 1} aria-label={t("next")}>
              <Icon name="chevron" className="size-5 -rotate-90" />
            </button>
            <p className="sr-only" aria-live="polite">
              {t("position", { current: active + 1, total: count })}
            </p>
          </>
        ) : null}
      </div>
      {multiple ? (
        <div aria-hidden="true" data-testid="gallery-dots" className="mt-2.5 flex items-center justify-center gap-1.5">
          {images.map((image, position) => (
            <span
              key={image.key}
              className={cn("h-1.5 rounded-full transition-all motion-reduce:transition-none", position === active ? "w-4 bg-primary" : "w-1.5 bg-border")}
            />
          ))}
        </div>
      ) : null}
      {current.caption ? (
        <p aria-hidden="true" lang={current.caption.lang} className="mt-2 text-sm leading-6 text-text-secondary wrap-break-word">
          {current.caption.text}
        </p>
      ) : null}
    </section>
  );
}
