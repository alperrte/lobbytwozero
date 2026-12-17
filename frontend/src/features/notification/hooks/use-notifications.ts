"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { notificationApi, type NotificationApi } from "../services/notification-api";
import type { NotificationItem } from "../types/notification.types";

export type NotificationsStatus = "idle" | "loading" | "ready" | "error";

type State = {
  /** Durumun ait olduğu hesap; hesap değişince eski veri gösterilmez. */
  accountId: string;
  items: NotificationItem[];
  nextCursor: string | null;
  status: NotificationsStatus;
  loadingMore: boolean;
  unreadCount: number;
  /** Listenin alındığı an (göreli zaman metni bu ana göre yazılır). */
  loadedAt: number;
};

/** Pencere odağı / görünürlük dönüşünde sayaç en sık bu aralıkla tazelenir (sürekli yoklama yoktur). */
const REFRESH_THROTTLE_MS = 30_000;

const initial = (accountId: string): State => ({
  accountId,
  items: [],
  nextCursor: null,
  status: "idle",
  loadingMore: false,
  unreadCount: 0,
  loadedAt: 0
});

/**
 * Giriş yapmış kullanıcının bildirimleri. Sayaç oturum açılınca, pencere odağa dönünce (en çok 30 sn'de bir) ve panel
 * açılınca alınır; liste yalnız panel açılınca yüklenir. Zamanlayıcıyla yoklama, WebSocket veya SSE kullanılmaz.
 * Okundu işaretleme iyimser uygulanır; istek başarısız olursa sayaç sunucudan yeniden alınır.
 */
export function useNotifications(accountId: string | null, api: NotificationApi = notificationApi) {
  const [state, setState] = useState<State | null>(null);
  const lastCountAt = useRef(0);
  const current = accountId !== null && state?.accountId === accountId ? state : accountId === null ? null : initial(accountId);

  const update = useCallback(
    (owner: string, change: (previous: State) => State) =>
      setState((previous) => change(previous?.accountId === owner ? previous : initial(owner))),
    []
  );

  const refreshCount = useCallback(
    (owner: string, signal?: AbortSignal) => {
      lastCountAt.current = Date.now();
      api.unreadCount(signal).then(
        (count) => update(owner, (previous) => ({ ...previous, unreadCount: count })),
        () => undefined
      );
    },
    [api, update]
  );

  useEffect(() => {
    if (accountId === null) return;
    const controller = new AbortController();
    refreshCount(accountId, controller.signal);
    const onReturn = () => {
      if (document.visibilityState === "visible" && Date.now() - lastCountAt.current >= REFRESH_THROTTLE_MS) {
        refreshCount(accountId);
      }
    };
    window.addEventListener("focus", onReturn);
    document.addEventListener("visibilitychange", onReturn);
    return () => {
      controller.abort();
      window.removeEventListener("focus", onReturn);
      document.removeEventListener("visibilitychange", onReturn);
    };
  }, [accountId, refreshCount]);

  const loadFirstPage = useCallback(() => {
    if (accountId === null) return;
    const owner = accountId;
    update(owner, (previous) => ({ ...previous, status: previous.items.length > 0 ? previous.status : "loading" }));
    refreshCount(owner);
    api.list(null).then(
      (page) =>
        update(owner, (previous) => ({
          ...previous,
          items: page.items,
          nextCursor: page.nextCursor,
          status: "ready",
          loadedAt: Date.now()
        })),
      () => update(owner, (previous) => ({ ...previous, status: previous.items.length > 0 ? "ready" : "error" }))
    );
  }, [accountId, api, refreshCount, update]);

  const loadMore = () => {
    if (accountId === null || !current?.nextCursor || current.loadingMore) return;
    const owner = accountId;
    const cursor = current.nextCursor;
    update(owner, (previous) => ({ ...previous, loadingMore: true }));
    api.list(cursor).then(
      (page) =>
        update(owner, (previous) => {
          const known = new Set(previous.items.map((item) => item.id));
          return {
            ...previous,
            items: [...previous.items, ...page.items.filter((item) => !known.has(item.id))],
            nextCursor: page.nextCursor,
            loadingMore: false
          };
        }),
      () => update(owner, (previous) => ({ ...previous, loadingMore: false }))
    );
  };

  const markRead = (id: string) => {
    if (accountId === null) return;
    const owner = accountId;
    const target = current?.items.find((item) => item.id === id);
    if (!target || target.read) return;
    update(owner, (previous) => ({
      ...previous,
      items: previous.items.map((item) => (item.id === id ? { ...item, read: true } : item)),
      unreadCount: Math.max(0, previous.unreadCount - 1)
    }));
    api.markRead(id).catch(() => refreshCount(owner));
  };

  const markAllRead = useCallback(() => {
    if (accountId === null) return;
    const owner = accountId;
    update(owner, (previous) => ({
      ...previous,
      items: previous.items.map((item) => ({ ...item, read: true })),
      unreadCount: 0
    }));
    api.markAllRead().catch(() => refreshCount(owner));
  }, [accountId, api, refreshCount, update]);

  return { state: current, loadFirstPage, loadMore, markRead, markAllRead };
}
