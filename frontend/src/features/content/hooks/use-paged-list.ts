"use client";

import { useEffect, useRef, useState } from "react";
import { isAbort } from "../services/content-errors";
import type { Page } from "../types/content.types";

// `key`, durumun hangi liste anahtarına ait olduğunu söyler: anahtar değişince eski durum görünmez (yarış engeli).
type ListState<T> = { key: string; items: T[]; nextCursor: string | null; error?: unknown; loadingMore: boolean; moreError?: unknown };

/**
 * İmleçli (keyset) sayfalama. `key` değişince liste baştan yüklenir ve eski veri görünmez; sonraki sayfa aynı filtrelerle
 * istenir (imleç opaktır). Tekrarlayan kimlikler elenir; "daha fazla" isteği tek uçuştur.
 */
export function usePagedList<T extends { id: string }>(key: string | null, fetchPage: (cursor: string | null, signal: AbortSignal) => Promise<Page<T>>) {
  // `revision` "yeniden yükle" için anahtara eklenir; `moreController` süren "daha fazla" isteğini iptal edebilmek içindir.
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState<ListState<T>>();
  const moreController = useRef<AbortController | null>(null);
  // Her render'daki güncel `fetchPage` ref'e yazılır; ilk yükleme efekti işleve değil yalnız anahtara bağlı kalır.
  const fetchRef = useRef(fetchPage);
  useEffect(() => {
    fetchRef.current = fetchPage;
  });
  const fullKey = key === null ? null : `${key}#${revision}`;

  useEffect(() => {
    if (fullKey === null) return;
    // Temizlikte `active` bayrağı ve iptal, anahtar değişince geç gelen eski yanıtın yeni listeyi ezmesini önler.
    const controller = new AbortController();
    let active = true;
    fetchRef.current(null, controller.signal).then(
      (page) => active && setState({ key: fullKey, items: page.items, nextCursor: page.nextCursor, loadingMore: false }),
      (error: unknown) => {
        if (active && !isAbort(error)) setState({ key: fullKey, items: [], nextCursor: null, error, loadingMore: false });
      }
    );
    return () => {
      active = false;
      controller.abort();
      moreController.current?.abort();
    };
  }, [fullKey]);

  // Yalnız geçerli anahtara ait durum gösterilir; aksi hâlde `loading` true olur.
  const current = fullKey !== null && state?.key === fullKey ? state : undefined;

  /** Sonraki sayfa: aynı imleç ve filtrelerle tek uçuşlu istek; hata `moreError` olarak kalır, liste bozulmaz. */
  function loadMore() {
    if (!current || current.loadingMore || current.nextCursor === null) return;
    const cursor = current.nextCursor;
    const controller = new AbortController();
    moreController.current = controller;
    setState({ ...current, loadingMore: true, moreError: undefined });
    fetchRef.current(cursor, controller.signal).then(
      (page) =>
        setState((previous) => {
          if (!previous || previous.key !== fullKey) return previous;
          const known = new Set(previous.items.map((item) => item.id));
          return { ...previous, items: [...previous.items, ...page.items.filter((item) => !known.has(item.id))], nextCursor: page.nextCursor, loadingMore: false };
        }),
      (error: unknown) => {
        if (isAbort(error)) return;
        setState((previous) => (previous && previous.key === fullKey ? { ...previous, loadingMore: false, moreError: error } : previous));
      }
    );
  }

  // Yerel değişiklik (oy, silme, ekleme) yalnız hâlâ geçerli anahtara uygulanır.
  function mutate(change: (items: T[]) => T[]) {
    setState((previous) => (previous && previous.key === fullKey ? { ...previous, items: change(previous.items) } : previous));
  }

  return {
    items: current?.items ?? [],
    loading: fullKey !== null && !current,
    error: current?.error,
    hasMore: current?.nextCursor != null,
    loadingMore: current?.loadingMore ?? false,
    moreError: current?.moreError,
    loadMore,
    reload: () => setRevision((value) => value + 1),
    /** Tek öğeyi yerinde günceller (sunucu yanıtı geldikten sonra). */
    update: (id: string, change: (item: T) => T) => mutate((items) => items.map((item) => (item.id === id ? change(item) : item))),
    /** Sunucunun kabul ettiği yeni öğeyi listenin sonuna ekler (zaten varsa eklemez). */
    append: (item: T) => mutate((items) => (items.some((existing) => existing.id === item.id) ? items : [...items, item])),
    /** Öğeyi listeden düşürür (silme başarılı olunca). */
    remove: (id: string) => mutate((items) => items.filter((item) => item.id !== id))
  };
}
