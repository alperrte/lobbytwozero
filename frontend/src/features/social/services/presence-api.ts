import { socialRequest } from "./social-http";
import type { UserId } from "../types/social.types";

/**
 * Arkadaşların çevrimiçi durumu. Kaynak messaging-service'tir (`docs/api.md` → `## MESSAGING`); yalnız arkadaş olan ve
 * şu an çevrimiçi olan kimlikler döner.
 */
export function friendPresence(ids: readonly UserId[], signal?: AbortSignal) {
  const query = new URLSearchParams({ userIds: ids.join(",") });
  return socialRequest<{ online: UserId[] }>(`/api/v1/messaging/presence?${query.toString()}`, { signal });
}
