"use client";

import { useEffect, useState } from "react";
import { friendPresence } from "../services/presence-api";
import type { UserId } from "../types/social.types";

const POLL_MS = 30_000;
/** Uç bir seferde en çok bu kadar kişi alır; fazlası parça parça sorulur. */
const MAX_IDS = 50;

/**
 * Verilen arkadaşlardan çevrimiçi olanlar. Durum bilinmiyorsa (henüz gelmedi ya da istek başarısız) `null` döner; arayüz
 * o zaman hiçbir durum yazmaz (web-rules §1 "Dürüst veri").
 */
export function useFriendPresence(ids: readonly UserId[]): ReadonlySet<UserId> | null {
  const key = ids.join(",");
  const [presence, setPresence] = useState<{ key: string; online: ReadonlySet<UserId> | null } | null>(null);

  useEffect(() => {
    if (!key) return;
    const controller = new AbortController();
    const refresh = () => {
      if (document.visibilityState === "hidden") return;
      const all = key.split(",");
      const parts = Array.from({ length: Math.ceil(all.length / MAX_IDS) }, (_, index) =>
        all.slice(index * MAX_IDS, (index + 1) * MAX_IDS)
      );
      Promise.all(parts.map((part) => friendPresence(part, controller.signal))).then(
        (responses) => setPresence({ key, online: new Set(responses.flatMap((response) => response.online)) }),
        () => {
          if (!controller.signal.aborted) setPresence({ key, online: null });
        }
      );
    };
    refresh();
    const timer = setInterval(refresh, POLL_MS);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      controller.abort();
      clearInterval(timer);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [key]);

  return presence?.key === key ? presence.online : null;
}
