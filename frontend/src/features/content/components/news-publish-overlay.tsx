"use client";

import { useEffect, useId, useRef } from "react";
import Image from "next/image";
import { useTranslations } from "next-intl";
import { lockPageScroll } from "@/shared/lib/ui/scroll-lock";

/**
 * Haber veya resmî duyuru kaydetme isteği sürerken sayfayı kilitleyen modal ilerleme katmanı; yapay bekleme veya ilerleme yüzdesi
 * yoktur (istek bitince editör bileşeni katmanı kaldırır). `announcement` metni ve "haber" ipucu satırını değiştirir.
 * Esc ile kapatılamaz (`onCancel` engellenir).
 */
export function NewsPublishOverlay({ announcement = false }: { announcement?: boolean }) {
  const t = useTranslations("Content.editor");
  const titleId = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);

  // Katman bağlanınca modal olarak açılır ve sayfa kaydırması kilitlenir; kaldırılırken ikisi de geri alınır.
  useEffect(() => {
    const dialog = dialogRef.current;
    dialog?.showModal();
    const unlock = lockPageScroll();
    return () => { dialog?.close(); unlock(); };
  }, []);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      aria-busy="true"
      onCancel={(event) => event.preventDefault()}
      className="fixed inset-0 m-auto max-h-none max-w-none border-0 bg-transparent p-0 text-text-primary backdrop:bg-scrim backdrop:backdrop-blur-md"
    >
      <div className="flex w-[min(19rem,calc(100vw-2rem))] flex-col items-center gap-5 rounded-2xl border border-border bg-surface px-8 py-9 shadow-popover">
        {/* Dönen halkalar ve logo yalnız süslemedir; durum metni aşağıdaki canlı bölgede okunur. */}
        <div aria-hidden="true" className="relative size-28">
          <svg viewBox="0 0 120 120" className="absolute inset-0 size-full">
            <circle className="ltz-news-ring-outer" cx="60" cy="60" r="54" fill="none" stroke="var(--ltz-primary)" strokeWidth="4" strokeDasharray="20 13.93" />
            <circle className="ltz-news-ring-inner" cx="60" cy="60" r="44" fill="none" stroke="var(--ltz-accent)" strokeOpacity="0.7" strokeWidth="2" strokeDasharray="6 17.04" />
          </svg>
          <Image src="/assets/brand/ltz-mark.png" alt="" width={256} height={181} sizes="48px" className="ltz-news-mark absolute left-1/2 top-1/2 w-12 -translate-x-1/2 -translate-y-1/2" />
        </div>
        <div role="status" aria-live="polite" className="space-y-3 text-center">
          <p id={titleId} className="font-display text-lg font-semibold text-brand-text">{t(announcement ? "publishingAnnouncementOverlay" : "publishingOverlay")}</p>
          <div aria-hidden="true" className="flex justify-center gap-1">
            {Array.from({ length: 8 }, (_, index) => <span key={index} className="ltz-news-segment" style={{ animationDelay: `${index * 110}ms` }} />)}
          </div>
          {!announcement ? <p className="text-xs text-text-secondary">{t("publishingNews")}</p> : null}
        </div>
      </div>
    </dialog>
  );
}
