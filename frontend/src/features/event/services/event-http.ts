import { ApiHttpError, apiRequest } from "@/shared/lib/api/client";
import { CSRF_HEADER, CSRF_PATH, readCsrfCookie } from "@/shared/lib/session/csrf";

/**
 * Event isteklerinin tek geçidi. Okumalar ortak istemciden geçer (çerez + otomatik oturum yenileme); yazmalar önce CSRF
 * çerezini hazırlar ve aynı değeri başlıkta gönderir (Gateway çift gönderim kuralı). Token hiçbir depoya yazılmaz.
 * Yazmalar bilinmeyen sonuçta (ağ kopması, 5xx) otomatik tekrarlanmaz; yalnız CSRF reddinde bir kez yeniden denenir.
 */
type GatewayPath = `/api/v1/${string}`;

/** Okuma isteğini önbelleğe almadan iletir ve ekran değişiminde iptale izin verir. */
export function eventGet<T>(path: GatewayPath, signal?: AbortSignal): Promise<T> {
  return apiRequest<T>(path, { signal, cache: "no-store", headers: { Accept: "application/json" } });
}

/** Geçerli çerezi kullanır. Yenileme istendiyse önce Gateway üzerinden yeni değeri alır. */
async function csrfToken(forceRefresh: boolean): Promise<string> {
  const existing = forceRefresh ? null : readCsrfCookie();
  if (existing) return existing;
  await apiRequest(CSRF_PATH, { cache: "no-store", headers: { Accept: "application/json" } });
  const token = readCsrfCookie();
  if (!token) throw new Error("CSRF_UNAVAILABLE");
  return token;
}

/** Yalnız geçersiz CSRF yanıtında bir kez daha dener. Sonucu belirsiz yazmaları tekrarlamaz. */
export async function eventSend<T>(path: GatewayPath, method: "POST" | "PUT" | "DELETE", body?: unknown, signal?: AbortSignal): Promise<T> {
  let forceRefresh = false;
  for (;;) {
    const headers: Record<string, string> = { Accept: "application/json", [CSRF_HEADER]: await csrfToken(forceRefresh) };
    if (body !== undefined) headers["Content-Type"] = "application/json";
    try {
      return await apiRequest<T>(path, {
        method,
        headers,
        signal,
        cache: "no-store",
        body: body === undefined ? undefined : JSON.stringify(body)
      });
    } catch (error) {
      if (!forceRefresh && error instanceof ApiHttpError && error.status === 403 && error.code === "CSRF_TOKEN_INVALID") {
        forceRefresh = true;
        continue;
      }
      throw error;
    }
  }
}
