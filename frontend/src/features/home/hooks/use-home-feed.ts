"use client";

import { useEffect, useState } from "react";
import { loadHomeFeed, type FeedItem } from "../services/home-feed";
import type { ContentLocale } from "@/features/content/types/content.types";

const REFRESH_MS = 60_000;

export type HomeFeedState = { loading: boolean; items: FeedItem[]; loadedAt: number };

/**
 * Akışı yükler ve görünür sekmede dakikada bir yeniler ("canlı" his; WebSocket/SSE yok, yalnız yoklama). Oturum durumu
 * (`member`) değişince yeniden yüklenir. Eski veri, yenileme sürerken ekranda kalır.
 */
export function useHomeFeed(member: boolean, locale: ContentLocale, enabled: boolean): HomeFeedState {
  const [state, setState] = useState<HomeFeedState>({ loading: true, items: [], loadedAt: 0 });

  useEffect(() => {
    if (!enabled) return;
    let controller = new AbortController();
    let active = true;

    const run = () => {
      controller.abort();
      controller = new AbortController();
      const { signal } = controller;
      loadHomeFeed(member, { locale, signal }).then(
        (items) => {
          if (active && !signal.aborted) setState({ loading: false, items, loadedAt: Date.now() });
        },
        () => {
          if (active && !signal.aborted) setState((previous) => ({ ...previous, loading: false }));
        }
      );
    };

    run();
    const timer = setInterval(() => {
      if (document.visibilityState === "visible") run();
    }, REFRESH_MS);
    return () => {
      active = false;
      clearInterval(timer);
      controller.abort();
    };
  }, [member, locale, enabled]);

  return state;
}
