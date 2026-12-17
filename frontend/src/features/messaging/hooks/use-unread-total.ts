"use client";

import { useEffect, useState } from "react";
import { usePathname } from "@/shared/lib/i18n/navigation";
import { messagingApi } from "../services/messaging-api";

/** Mesajlar sayfası okunmamış sayısını değiştirdiğinde yayınlanır; rozet beklemeden yenilenir. */
export const UNREAD_CHANGED_EVENT = "ltz:messages-unread-changed";

export const UNREAD_POLL_MS = 30_000;

export function announceUnreadChanged() {
  window.dispatchEvent(new Event(UNREAD_CHANGED_EVENT));
}

/**
 * Toplam okunmamış sayısı. Her sayfada ikinci bir canlı akış açmamak için yoklanır: açılışta, sayfa değişince, sekme
 * yeniden görününce, {@link UNREAD_POLL_MS} aralığıyla ve {@link UNREAD_CHANGED_EVENT} gelince. İstek başarısız olursa
 * son bilinen değer kalır.
 */
export function useUnreadTotal(enabled: boolean): number {
  const pathname = usePathname();
  const [total, setTotal] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    const controller = new AbortController();
    const refresh = () => {
      if (document.visibilityState === "hidden") return;
      messagingApi.unreadTotal(controller.signal).then(
        (response) => setTotal(response.unreadCount),
        () => undefined
      );
    };
    refresh();
    const timer = window.setInterval(refresh, UNREAD_POLL_MS);
    window.addEventListener(UNREAD_CHANGED_EVENT, refresh);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      controller.abort();
      window.clearInterval(timer);
      window.removeEventListener(UNREAD_CHANGED_EVENT, refresh);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [enabled, pathname]);

  return enabled ? total : 0;
}
