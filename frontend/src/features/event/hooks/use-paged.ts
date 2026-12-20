"use client";

import { useEffect, useRef, useState } from "react";
import { isAbort } from "../services/event-errors";

type PageResult<T> = { items: T[]; hasNext: boolean; totalItems: number };
type State<T> = { key: string; items: T[]; page: number; hasNext: boolean; totalItems: number; error?: unknown; loadingMore: boolean; moreError?: unknown };

/**
 * Sayfa numaralı liste (Event `page`/`size`). `key` değişince liste baştan yüklenir ve eski veri görünmez; "daha fazla" aynı
 * filtrelerle sonraki sayfayı ister ve tek uçuştur. Tekrarlayan kimlikler elenir (arada eklenen kayıt sayfayı kaydırabilir).
 */
export function usePaged<T>(key: string | null, idOf: (item: T) => string, fetchPage: (page: number, signal: AbortSignal) => Promise<PageResult<T>>) {
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState<State<T>>();
  const fetchRef = useRef(fetchPage);
  const idRef = useRef(idOf);
  const moreController = useRef<AbortController | null>(null);
  useEffect(() => {
    fetchRef.current = fetchPage;
    idRef.current = idOf;
  });
  const fullKey = key === null ? null : `${key}#${revision}`;

  useEffect(() => {
    if (fullKey === null) return;
    const controller = new AbortController();
    let active = true;
    fetchRef.current(0, controller.signal).then(
      (page) => active && setState({ key: fullKey, items: page.items, page: 0, hasNext: page.hasNext, totalItems: page.totalItems, loadingMore: false }),
      (error: unknown) => {
        if (active && !isAbort(error)) setState({ key: fullKey, items: [], page: 0, hasNext: false, totalItems: 0, error, loadingMore: false });
      }
    );
    return () => {
      active = false;
      controller.abort();
      moreController.current?.abort();
    };
  }, [fullKey]);

  const current = fullKey !== null && state?.key === fullKey ? state : undefined;

  /** Filtre değişmişse eski sayfa yanıtını atar. Aynı kimliği önceki sayfalardan tekrar eklemez. */
  function loadMore() {
    if (!current || current.loadingMore || !current.hasNext) return;
    const next = current.page + 1;
    const controller = new AbortController();
    moreController.current = controller;
    setState({ ...current, loadingMore: true, moreError: undefined });
    fetchRef.current(next, controller.signal).then(
      (page) =>
        setState((previous) => {
          if (!previous || previous.key !== fullKey) return previous;
          const known = new Set(previous.items.map((item) => idRef.current(item)));
          return {
            ...previous,
            items: [...previous.items, ...page.items.filter((item) => !known.has(idRef.current(item)))],
            page: next,
            hasNext: page.hasNext,
            totalItems: page.totalItems,
            loadingMore: false
          };
        }),
      (error: unknown) => {
        if (isAbort(error)) return;
        setState((previous) => (previous && previous.key === fullKey ? { ...previous, loadingMore: false, moreError: error } : previous));
      }
    );
  }

  return {
    items: current?.items ?? [],
    totalItems: current?.totalItems ?? 0,
    loading: fullKey !== null && !current,
    error: current?.error,
    hasMore: current?.hasNext ?? false,
    loadingMore: current?.loadingMore ?? false,
    moreError: current?.moreError,
    loadMore,
    reload: () => setRevision((value) => value + 1)
  };
}
