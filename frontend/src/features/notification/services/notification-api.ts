import { ApiHttpError, apiRequest } from "@/shared/lib/api/client";
import { CSRF_HEADER, CSRF_PATH, readCsrfCookie } from "@/shared/lib/session/csrf";
import type { NotificationItem, NotificationPage } from "../types/notification.types";

/**
 * notification-service kullanıcı uçları (Gateway `/api/v1/notification/**`). Okumalar ortak istemciden geçer (çerez +
 * otomatik oturum yenileme); yazmalar önce CSRF çerezini hazırlar ve aynı değeri başlıkta gönderir. Kullanıcı kimliği
 * hiçbir istekte gönderilmez: sunucu yalnız oturumun kullanıcısının bildirimlerini döndürür. Yanıt biçimi doğrulanır;
 * beklenmeyen kayıt atlanır.
 */
const BASE = "/api/v1/notification";
export const PAGE_SIZE = 20;

export type NotificationApi = {
  list: (cursor: string | null, signal?: AbortSignal) => Promise<NotificationPage>;
  unreadCount: (signal?: AbortSignal) => Promise<number>;
  markRead: (id: string) => Promise<void>;
  markAllRead: () => Promise<void>;
};

function read<T>(path: `/${string}`, signal?: AbortSignal): Promise<T> {
  return apiRequest<T>(path, { signal, cache: "no-store", headers: { Accept: "application/json" } });
}

async function csrfToken(forceRefresh: boolean): Promise<string> {
  const existing = forceRefresh ? null : readCsrfCookie();
  if (existing) return existing;
  await apiRequest(CSRF_PATH, { cache: "no-store", headers: { Accept: "application/json" } });
  const token = readCsrfCookie();
  if (!token) throw new Error("CSRF_UNAVAILABLE");
  return token;
}

async function send(path: `/${string}`): Promise<void> {
  let forceRefresh = false;
  for (;;) {
    try {
      await apiRequest(path, {
        method: "POST",
        cache: "no-store",
        headers: { Accept: "application/json", [CSRF_HEADER]: await csrfToken(forceRefresh) }
      });
      return;
    } catch (error) {
      if (!forceRefresh && error instanceof ApiHttpError && error.status === 403 && error.code === "CSRF_TOKEN_INVALID") {
        forceRefresh = true;
        continue;
      }
      throw error;
    }
  }
}

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** Sunucu yanıtındaki tek kaydı doğrular; biçimi bozuk kayıt `null` olur. */
export function parseNotification(value: unknown): NotificationItem | null {
  if (!isRecord(value)) return null;
  const { id, type, params, target, read: isRead, createdAt } = value;
  if (typeof id !== "string" || typeof type !== "string" || typeof isRead !== "boolean" || typeof createdAt !== "string") {
    return null;
  }
  const parsedTarget =
    isRecord(target) && typeof target.type === "string" && typeof target.id === "string"
      ? { type: target.type, id: target.id }
      : null;
  return { id, type, params: isRecord(params) ? params : {}, target: parsedTarget, read: isRead, createdAt };
}

export function parsePage(value: unknown): NotificationPage {
  if (!isRecord(value) || !Array.isArray(value.items)) return { items: [], nextCursor: null };
  const items = value.items.map(parseNotification).filter((item): item is NotificationItem => item !== null);
  return { items, nextCursor: typeof value.nextCursor === "string" ? value.nextCursor : null };
}

export const notificationApi: NotificationApi = {
  async list(cursor, signal) {
    const query = new URLSearchParams({ limit: String(PAGE_SIZE) });
    if (cursor) query.set("cursor", cursor);
    return parsePage(await read<unknown>(`${BASE}/notifications?${query.toString()}`, signal));
  },
  async unreadCount(signal) {
    const body = await read<unknown>(`${BASE}/notifications/unread-count`, signal);
    return isRecord(body) && typeof body.unreadCount === "number" ? Math.max(0, body.unreadCount) : 0;
  },
  markRead: (id) => send(`${BASE}/notifications/${encodeURIComponent(id)}/read`),
  markAllRead: () => send(`${BASE}/notifications/read-all`)
};
