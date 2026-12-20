"use client";

import { useEffect, useEffectEvent, useState } from "react";
import { fetchGameCards, fetchUserCards } from "../services/event-api";
import { isAbort } from "../services/event-errors";
import { DELETED_ACCOUNT_ID, DIRECTORY_BATCH_SIZE, type GameCard, type UserCard } from "../types/event.types";

/** Çözülme durumu: `loading` (henüz bilinmiyor), `missing` (yanıtta yok ya da okunamadı), `deleted` (silinmiş hesap/düzenleyici). */
export type Lookup<T> = { state: "loading" } | { state: "missing" } | { state: "deleted" } | { state: "found"; value: T };

/**
 * Ekrandaki kimliklerin kartlarını TOPLU okur (kart başına istek yok; N+1 yok). Sonuç bileşen ömrü boyunca bellekte tutulur,
 * kalıcı önbelleğe yazılmaz. Okuma hatasında içerik yine gösterilir; ad yerine nötr yer tutucu çıkar.
 */
function useBatch<T>(ids: readonly (string | null)[], fetcher: (ids: string[], signal: AbortSignal) => Promise<T[]>, idOf: (item: T) => string) {
  const [known, setKnown] = useState<Record<string, T | null>>({});
  const wanted = [...new Set(ids.filter((id): id is string => !!id && id !== DELETED_ACCOUNT_ID))].sort();
  const missing = wanted.filter((id) => !(id in known)).slice(0, DIRECTORY_BATCH_SIZE);
  const missingKey = missing.join(",");

  const load = useEffectEvent((batch: string[], signal: AbortSignal) =>
    fetcher(batch, signal).then(
      (items) => {
        const found = new Map(items.map((item) => [idOf(item), item]));
        setKnown((previous) => ({ ...previous, ...Object.fromEntries(batch.map((id) => [id, found.get(id) ?? null])) }));
      },
      (error: unknown) => {
        if (!isAbort(error)) setKnown((previous) => ({ ...previous, ...Object.fromEntries(batch.map((id) => [id, null])) }));
      }
    )
  );

  useEffect(() => {
    if (!missingKey) return;
    const controller = new AbortController();
    void load(missingKey.split(","), controller.signal);
    return () => controller.abort();
  }, [missingKey]);

  return (id: string | null): Lookup<T> => {
    if (!id || id === DELETED_ACCOUNT_ID) return { state: "deleted" };
    if (!(id in known)) return { state: "loading" };
    const value = known[id];
    return value ? { state: "found", value } : { state: "missing" };
  };
}

/** Düzenleyici ve katılımcı adları: User toplu ucu. `null` kimlik silinmiş düzenleyicidir. */
export function useUsers(ids: readonly (string | null)[]) {
  return useBatch<UserCard>(ids, fetchUserCards, (user) => user.userId);
}

/** Ekrandaki oyun kimliklerini toplu çözer ve kartlara kimlikle erişim sağlar. */
export function useGames(ids: readonly (string | null)[]) {
  return useBatch<GameCard>(ids, fetchGameCards, (game) => game.gameId);
}
