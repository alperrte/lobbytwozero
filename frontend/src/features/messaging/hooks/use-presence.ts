import { useEffect, useState } from "react";
import type { ConversationId, UserId } from "../types/messaging.types";
import { useMessaging } from "./use-messaging";

export const PRESENCE_POLL_MS = 30_000;

const NOBODY: readonly UserId[] = [];

/** Açık sohbetin çevrimiçi üyeleri. İstek başarısız olursa kimse çevrimiçi gösterilmez. */
export function usePresence(conversationId: ConversationId): readonly UserId[] {
  const { api } = useMessaging();
  const [presence, setPresence] = useState<{ id: ConversationId; online: readonly UserId[] } | null>(null);

  useEffect(() => {
    let active = true;
    const refresh = () => {
      if (document.visibilityState === "hidden") return;
      api.presence(conversationId).then(
        (response) => {
          if (active) setPresence({ id: conversationId, online: response.online });
        },
        () => {
          if (active) setPresence({ id: conversationId, online: NOBODY });
        }
      );
    };
    refresh();
    const timer = setInterval(refresh, PRESENCE_POLL_MS);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      active = false;
      clearInterval(timer);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [api, conversationId]);

  return presence?.id === conversationId ? presence.online : NOBODY;
}
