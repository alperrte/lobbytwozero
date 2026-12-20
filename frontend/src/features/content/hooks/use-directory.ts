"use client";

import { useEffect, useEffectEvent, useState } from "react";
import { fetchAuthorCards, fetchGameCards } from "../services/content-api";
import { isAbort } from "../services/content-errors";
import { LIMITS } from "../schemas/content.schema";
import { DELETED_ACCOUNT_ID, type AuthorCard, type GameCard, type Lookup } from "../types/content.types";

/**
 * Ekrandaki kimliklerin kartlarını TOPLU okur (kart başına istek yok; web-rules §7.1). Sonuç bileşen ömrü boyunca bellekte
 * tutulur, kalıcı önbelleğe yazılmaz. Okuma hatasında içerik yine gösterilir; ad yerine nötr yer tutucu çıkar.
 */
function useBatch<T>(ids: readonly (string | null)[], fetcher: (ids: string[], signal: AbortSignal) => Promise<T[]>, idOf: (item: T) => string) {
  // `known`: kimlik → kart; `null` "sorgulandı ama bulunamadı/okunamadı" demektir (tekrar istenmez).
  const [known, setKnown] = useState<Record<string, T | null>>({});
  // Kimlikler tekilleştirilip sıralanır (sıra farkı efekti gereksiz tetiklemez); silinmiş hesap kimliği sunucuya gönderilmez
  // ve yalnız henüz bilinmeyenler istenir.
  const wanted = [...new Set(ids.filter((id): id is string => !!id && id !== DELETED_ACCOUNT_ID))].sort();
  const missing = wanted.filter((id) => !(id in known));
  const missingKey = missing.join(",");

  // Efekt olayı: en güncel `fetcher`/`idOf`'u okur ama efektin bağımlılığı olmaz.
  const load = useEffectEvent((batch: string[], signal: AbortSignal) =>
    fetcher(batch, signal).then(
      (items) => {
        // Yanıtta olmayan kimlik `null` yazılır: kart bulunamadı sayılır ve her render'da yeniden sorgulanmaz.
        const found = new Map(items.map((item) => [idOf(item), item]));
        setKnown((previous) => ({ ...previous, ...Object.fromEntries(batch.map((id) => [id, found.get(id) ?? null])) }));
      },
      (error: unknown) => {
        // İptal (bileşen kapandı ya da kimlik kümesi değişti) hata değildir; gerçek hatada içerik yine görünür, ad yer tutucu olur.
        if (!isAbort(error)) setKnown((previous) => ({ ...previous, ...Object.fromEntries(batch.map((id) => [id, null])) }));
      }
    )
  );

  // Bilinmeyen kimlik kümesi değişince tek toplu istek atılır; küme değişirse önceki istek iptal edilir. Bir istekte en çok
  // `batchIds` kimlik gider, kalanlar sonuç gelince bir sonraki turda istenir.
  useEffect(() => {
    if (!missingKey) return;
    const controller = new AbortController();
    void load(missingKey.split(",").slice(0, LIMITS.batchIds), controller.signal);
    return () => controller.abort();
  }, [missingKey]);

  // Çözümleyici: `null` kimlik "yok", silinmiş hesap "deleted", henüz sorgulanmayan "loading" döner.
  return (id: string | null): Lookup<T> => {
    if (!id) return { state: "missing" };
    if (id === DELETED_ACCOUNT_ID) return { state: "deleted" };
    if (!(id in known)) return { state: "loading" };
    const value = known[id];
    return value ? { state: "found", value } : { state: "missing" };
  };
}

/** Yazar kartlarını (User toplu ucu) kimliğe göre çözen işlev döner. */
export function useAuthors(ids: readonly (string | null)[]) {
  return useBatch<AuthorCard>(ids, fetchAuthorCards, (author) => author.userId);
}

/** Oyun kartlarını (Game toplu ucu) kimliğe göre çözen işlev döner. */
export function useGames(ids: readonly (string | null)[]) {
  return useBatch<GameCard>(ids, fetchGameCards, (game) => game.gameId);
}
