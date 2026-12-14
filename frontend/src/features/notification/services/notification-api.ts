import { ApiHttpError, apiRequest } from "@/shared/lib/api/client";
import { CSRF_HEADER, CSRF_PATH, readCsrfCookie } from "@/shared/lib/session/csrf";
import type { NotificationPage } from "../types/notification.types";

/**
 * notification-service istemcisi (`docs/api.md` → `## NOTIFICATION`). Kimlik yalnız oturum çerezinden gelir. Durum
 * değiştiren istekler Gateway'in CSRF denetimine takılır; `403 CSRF_TOKEN_INVALID` dönerse çerez yenilenip bir kez
 * tekrarlanır (istek servise ulaşmamıştır).
 */
const BASE = "/api/v1/notification/notifications";
const TIMEOUT_MS = 10_000;
const PAGE_SIZE = 30;

async function csrfToken(refresh: boolean): Promise<string> {
  let token = refresh ? null : readCsrfCookie();
  if (!token) {
    await apiRequest(CSRF_PATH, { cache: "no-store", signal: AbortSignal.timeout(TIMEOUT_MS) });
    token = readCsrfCookie();
  }
  if (!token) {
    throw new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" });
  }
  return token;
}

async function post(path: `/${string}`): Promise<void> {
  for (let attempt = 0; ; attempt += 1) {
    const token = await csrfToken(attempt > 0);
    try {
      await apiRequest<void>(path, {
        method: "POST",
        cache: "no-store",
        signal: AbortSignal.timeout(TIMEOUT_MS),
        headers: { [CSRF_HEADER]: token }
      });
      return;
    } catch (error) {
      const rejected = error instanceof ApiHttpError && error.status === 403 && error.code === "CSRF_TOKEN_INVALID";
      if (!rejected || attempt > 0) throw error;
    }
  }
}

export const notificationApi = {
  list() {
    return apiRequest<NotificationPage>(`${BASE}?limit=${PAGE_SIZE}`, {
      cache: "no-store",
      signal: AbortSignal.timeout(TIMEOUT_MS)
    });
  },

  markRead(notificationId: string) {
    return post(`${BASE}/${encodeURIComponent(notificationId)}/read`);
  },

  /** `subjectId` verilirse yalnız o sohbetin bildirimleri okunur. */
  markAllRead(subjectId?: string) {
    return post(`${BASE}/read-all${subjectId ? `?subjectId=${encodeURIComponent(subjectId)}` : ""}`);
  }
};
