"use client";

import { useEffect, useRef, useState } from "react";
import { isAbort } from "../services/community-errors";
import { dropListSnapshot, loadListSnapshot, rememberListScroll, saveListSnapshot } from "../services/list-snapshot";

type Page<T> = { items: T[]; nextCursor: string | null };

type ListState<T> = {
  key: string;
  items: T[];
  nextCursor: string | null;
  error?: unknown;
  loadingMore: boolean;
  moreError?: unknown;
};

/** Kaydırma konumu çizimden sonra geri yüklenir; Next gezinme sonrası sayfayı başa sarabildiği için birkaç kez denenir (ms). */
export const RESTORE_DELAYS = [0, 150, 400, 800, 1400] as const;
/** Kaydırma konumu, kaydırma durduktan bu kadar sonra (ms) anlık görüntüye yazılır. */
export const SCROLL_SAVE_DELAY_MS = 120;
/** Sayfa konumu kayıtlı konumdan bu kadar pikselden az sapıyorsa yeniden kaydırılmaz. */
export const SCROLL_TOLERANCE_PX = 2;

/**
 * İmleçli (keyset) sayfalama kancası. Akış, forum konuları ve kullanıcı gönderileri listeleri kullanır.
 *
 * Veri akışı: `fetchPage` (bileşenin verdiği, genelde `features/community/services` içindeki bir istek) ilk sayfayı
 * `cursor = null` ile, sonrakileri sunucunun verdiği `nextCursor` ile ister. `key` değişince (süzgeç, sıralama, kapsam)
 * eski veri görünmez ve liste baştan yüklenir; sonraki sayfa aynı süzgeç ve `sort` ile istenir (imleç bunları taşımaz).
 * Tekrarlayan kimlikler elenir; eşzamanlı "daha fazla" istekleri tek uçuştur. `key === null` istek atmaz (yükleniyor).
 *
 * `snapshot: true` verilirse yüklenmiş sayfalar ve kaydırma konumu bellek içi anlık görüntüye yazılır (`list-snapshot`):
 * gönderi detayından geri dönünce liste yeniden istenmez, kullanıcı kaldığı yerden devam eder.
 *
 * Dönen `update/remove/prepend/append` yerel (iyimser olmayan, sunucu yanıtına dayanan) liste değişiklikleri içindir;
 * `reload` anlık görüntüyü atıp listeyi baştan ister. `error` ilk sayfa, `moreError` sonraki sayfa hatasıdır.
 */
export function usePagedList<T extends { id: string }>(
  key: string | null,
  fetchPage: (cursor: string | null, signal: AbortSignal) => Promise<Page<T>>,
  options: { snapshot?: boolean } = {}
) {
  const useSnapshot = options.snapshot === true;
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState<ListState<T>>();
  const moreController = useRef<AbortController | null>(null);
  // Son `fetchPage` (filtreler dahil) yalnız efekt ve olay işleyicilerinde okunur; anahtar değişince efekt yeniden çalışır.
  const fetchRef = useRef(fetchPage);
  useEffect(() => {
    fetchRef.current = fetchPage;
  });
  const fullKey = key === null ? null : `${key}#${revision}`;
  const snapshot = useSnapshot && key !== null ? loadListSnapshot<T>(key) : undefined;

  const current: ListState<T> | undefined =
    fullKey !== null && state?.key === fullKey
      ? state
      : fullKey !== null && snapshot
        ? { key: fullKey, items: snapshot.items, nextCursor: snapshot.nextCursor, loadingMore: false }
        : undefined;

  useEffect(() => {
    if (fullKey === null || key === null) return;
    const saved = useSnapshot ? loadListSnapshot<T>(key) : undefined;
    if (saved) {
      if (saved.scrollY <= 0) return;
      let userScrolled = false;
      const stop = () => {
        userScrolled = true;
      };
      window.addEventListener("wheel", stop, { passive: true });
      window.addEventListener("touchstart", stop, { passive: true });
      window.addEventListener("keydown", stop);
      const timers = RESTORE_DELAYS.map((delay) =>
        window.setTimeout(() => {
          if (!userScrolled && Math.abs(window.scrollY - saved.scrollY) > SCROLL_TOLERANCE_PX) window.scrollTo(0, saved.scrollY);
        }, delay)
      );
      return () => {
        timers.forEach((timer) => window.clearTimeout(timer));
        window.removeEventListener("wheel", stop);
        window.removeEventListener("touchstart", stop);
        window.removeEventListener("keydown", stop);
      };
    }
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
    // Anlık görüntü yalnız anahtar değişiminde okunur; sonraki kayıtlar bu efekti yeniden çalıştırmamalıdır.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [fullKey]);

  // Yüklenmiş liste anlık görüntüye yazılır; kaydırma konumu kaydırdıkça (gecikmeli) güncellenir.
  const currentItems = current?.items;
  const currentCursor = current?.nextCursor ?? null;
  const currentError = current?.error;
  useEffect(() => {
    if (!useSnapshot || key === null || currentItems === undefined || currentError) return;
    saveListSnapshot(key, currentItems, currentCursor, window.scrollY);
  }, [useSnapshot, key, currentItems, currentCursor, currentError]);

  useEffect(() => {
    if (!useSnapshot || key === null) return;
    let timer: ReturnType<typeof setTimeout> | undefined;
    // Başka sayfaya geçerken Next'in başa sarma hareketi (scrollY=0) yeni konum olarak yazılmasın: bekleyen kayıt temizlikte iptal edilir.
    function onScroll() {
      if (timer) clearTimeout(timer);
      timer = setTimeout(() => rememberListScroll(key as string, window.scrollY), SCROLL_SAVE_DELAY_MS);
    }
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => {
      if (timer) clearTimeout(timer);
      window.removeEventListener("scroll", onScroll);
    };
  }, [useSnapshot, key]);

  /** Anlık görüntüden gelen liste henüz duruma yazılmamış olabilir: değişiklikler o temel üzerinden uygulanır. */
  function change(apply: (base: ListState<T>) => ListState<T>) {
    if (!current) return;
    const base = current;
    setState((previous) => apply(previous && previous.key === fullKey ? previous : base));
  }

  function loadMore() {
    if (!current || current.loadingMore || current.nextCursor === null) return;
    const cursor = current.nextCursor;
    const controller = new AbortController();
    moreController.current = controller;
    change((base) => ({ ...base, loadingMore: true, moreError: undefined }));
    fetchRef.current(cursor, controller.signal).then(
      (page) =>
        setState((previous) => {
          if (!previous || previous.key !== fullKey) return previous;
          const known = new Set(previous.items.map((item) => item.id));
          return {
            ...previous,
            items: [...previous.items, ...page.items.filter((item) => !known.has(item.id))],
            nextCursor: page.nextCursor,
            loadingMore: false
          };
        }),
      (error: unknown) => {
        if (isAbort(error)) return;
        setState((previous) => (previous && previous.key === fullKey ? { ...previous, loadingMore: false, moreError: error } : previous));
      }
    );
  }

  function update(id: string, next: (item: T) => T) {
    change((base) => ({ ...base, items: base.items.map((item) => (item.id === id ? next(item) : item)) }));
  }

  function remove(id: string) {
    change((base) => ({ ...base, items: base.items.filter((item) => item.id !== id) }));
  }

  function prepend(item: T) {
    change((base) => (base.items.some((existing) => existing.id === item.id) ? base : { ...base, items: [item, ...base.items] }));
  }

  function append(item: T) {
    change((base) => (base.items.some((existing) => existing.id === item.id) ? base : { ...base, items: [...base.items, item] }));
  }

  return {
    items: current?.items ?? [],
    loading: !current,
    error: current?.error,
    hasMore: current?.nextCursor != null,
    loadingMore: current?.loadingMore ?? false,
    moreError: current?.moreError,
    loadMore,
    reload: () => {
      if (key !== null) dropListSnapshot(key);
      setRevision((value) => value + 1);
    },
    update,
    remove,
    prepend,
    append
  };
}
