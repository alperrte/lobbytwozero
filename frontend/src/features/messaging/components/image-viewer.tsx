"use client";

import { useEffect, useRef } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { lockPageScroll } from "@/shared/lib/ui/scroll-lock";

/**
 * Sohbet görselinin uygulama içi tam ekran görüntüleyicisi. Yerel `<dialog>` modalıdır: odak içeride kalır, Esc ya da
 * boşluğa tıklama kapatır, odak görsele döner.
 */
export function ImageViewer({ src, onClose }: { src: string; onClose: () => void }) {
  const t = useTranslations("Messaging");
  const ref = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = ref.current;
    const previous = document.activeElement as HTMLElement | null;
    dialog?.showModal();
    const unlock = lockPageScroll();
    return () => {
      dialog?.close();
      unlock();
      previous?.focus();
    };
  }, []);

  return (
    <dialog
      ref={ref}
      aria-label={t("bubble.viewer")}
      // Görüntüleyicideki dokunuş, altındaki balonun uzun basma menüsünü açmasın.
      onPointerDown={(event) => event.stopPropagation()}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
      className="fixed inset-0 m-0 flex h-dvh max-h-none w-screen max-w-none items-center justify-center border-0 bg-black/90 p-4 sm:p-10"
    >
      <button
        type="button"
        onClick={onClose}
        aria-label={t("dialog.close")}
        className="absolute end-3 top-3 inline-flex size-11 items-center justify-center rounded-full bg-white/10 text-white transition-colors hover:bg-white/20 focus-visible:outline-2 focus-visible:outline-white"
      >
        <Icon name="close" />
      </button>
      {/* eslint-disable-next-line @next/next/no-img-element -- yetkili ek (no-store), Next görsel optimizasyonundan geçemez */}
      <img src={src} alt={t("bubble.imageAlt")} className="max-h-full max-w-full object-contain" onClick={onClose} />
    </dialog>
  );
}
