"use client";

import { useEffect, useEffectEvent, useState } from "react";
import { isAbort } from "../services/content-errors";

/** Seçici aramalarında son tuş vuruşundan sonra isteğin atılmasına kadar beklenen süre (her tuşta istek atılmaz). */
const SEARCH_DELAY_MS = 300;

type SearchResult<T> = { q: string; items: T[]; failed: boolean };

/**
 * Gecikmeli ve iptal edilebilir seçici araması (oyun ve etkinlik seçicileri). `query` değişince önceki bekleyiş ve istek
 * iptal edilir, 300 ms sonra tek istek atılır. `enabled` kapalıyken hiç istek atılmaz (oyun: metin yokken; etkinlik: liste
 * kapalıyken). Dönen sonuç yalnız GÜNCEL metne aittir; geç gelen eski yanıt gösterilmez (`undefined` = hâlâ aranıyor).
 * İptal hata sayılmaz; gerçek hata `failed: true` olarak döner ve arayüz bunu "aranamıyor" diye gösterir.
 */
export function useDebouncedSearch<T>(query: string, enabled: boolean, search: (q: string, signal: AbortSignal) => Promise<T[]>) {
  const [result, setResult] = useState<SearchResult<T>>();
  // Efekt olayı: en güncel `search` kullanılır ama efektin bağımlılığı olmaz (yalnız metin ve açık/kapalı durumu izlenir).
  const run = useEffectEvent(search);

  useEffect(() => {
    if (!enabled) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      run(query, controller.signal).then(
        (items) => setResult({ q: query, items, failed: false }),
        (error: unknown) => {
          if (!isAbort(error)) setResult({ q: query, items: [], failed: true });
        }
      );
    }, SEARCH_DELAY_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, enabled]);

  return result && result.q === query ? result : undefined;
}
