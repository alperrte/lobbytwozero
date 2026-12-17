"use client";

import { useEffect, useState } from "react";
import { enrichmentApi } from "@/features/recommendation/services/enrichment-api";
import { recommendationApi } from "@/features/recommendation/services/recommendation-api";
import { isAbortError } from "@/features/recommendation/services/recommendation-errors";

/** `invite`: gösterilecek kayıtlı öneri yok (rıza kapalı ya da hiç öneri üretilmemiş); kullanıcı "Sana Özel"e çağrılır. */
export type HomeForYouState =
  | { status: "loading" }
  | { status: "ready"; gameIds: string[] }
  | { status: "invite" }
  | { status: "failed" };

export const FOR_YOU_LIMIT = 10;

/**
 * Anasayfadaki "Sana özel" şeridi için son kayıtlı öneri çalışması. Sayfa açılışında YENİ ÖNERİ ÜRETİLMEZ (üretim kotası
 * ve geçmiş kaydı boşa harcanmaz). Rıza sunucuda açık değilse öneri ucuna hiç istek atılmaz: rıza kapalıyken o uçlar 403
 * döner ve öneri geçmişini siler, anasayfa bunu tetiklememelidir.
 */
export function useHomeForYou(): HomeForYouState {
  const [state, setState] = useState<HomeForYouState>({ status: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    (async () => {
      const consent = await enrichmentApi.getConsent(signal);
      if (!consent.recommendation) return { status: "invite" } as const;
      const page = await recommendationApi.listRuns({ size: 1 }, signal);
      const first = page.items[0];
      if (!first) return { status: "invite" } as const;
      const run = await recommendationApi.getRun(first.runId, signal);
      const gameIds = [...run.items].sort((a, b) => a.rank - b.rank).slice(0, FOR_YOU_LIMIT).map((item) => item.gameId);
      return gameIds.length > 0 ? ({ status: "ready", gameIds } as const) : ({ status: "invite" } as const);
    })().then(
      (next) => { if (!signal.aborted) setState(next); },
      (error: unknown) => { if (!isAbortError(error) && !signal.aborted) setState({ status: "failed" }); }
    );
    return () => controller.abort();
  }, []);

  return state;
}
