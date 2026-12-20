"use client";

import { useCallback, useSyncExternalStore, type RefObject } from "react";

/**
 * Öğenin içeriği kendi (sabit) yüksekliğinden uzun mu? Boyut ya da içerik değişince (ResizeObserver) güncellenir; kart
 * sabit boyutlu kaldığından "Devamını gör" yalnız metin gerçekten sığmadığında gösterilir. Sunucuda `false` döner.
 * Abonelik ve okuma işlevleri sabittir: aksi halde React her render'da gözlemciyi söküp yeniden kurar ve her kartta zorunlu
 * yerleşim (scrollHeight) ölçümü tetiklenir; akışta yazar/oyun bilgisi her geldiğinde tüm kartlar yeniden ölçülürdü.
 */
export function useOverflow(ref: RefObject<HTMLElement | null>): boolean {
  const subscribe = useCallback(
    (notify: () => void) => {
      const element = ref.current;
      if (!element || typeof ResizeObserver === "undefined") return () => {};
      const observer = new ResizeObserver(notify);
      const observeAll = () => {
        observer.disconnect();
        observer.observe(element);
        Array.from(element.children).forEach((child) => observer.observe(child));
      };
      observeAll();
      // Abonelik artık her render'da yenilenmediği için sonradan eklenen alt öğeler de izlenir (ör. düzenlenen metin).
      const children = typeof MutationObserver === "undefined" ? null : new MutationObserver(() => {
        observeAll();
        notify();
      });
      children?.observe(element, { childList: true });
      return () => {
        observer.disconnect();
        children?.disconnect();
      };
    },
    [ref]
  );
  const getSnapshot = useCallback(() => {
    const element = ref.current;
    return element ? element.scrollHeight > element.clientHeight + 1 : false;
  }, [ref]);
  return useSyncExternalStore(subscribe, getSnapshot, serverSnapshot);
}

function serverSnapshot() {
  return false;
}
