import { ApiHttpError, apiRequest } from "@/shared/lib/api/client";
import { CSRF_HEADER, CSRF_PATH, readCsrfCookie } from "@/shared/lib/session/csrf";

/**
 * Content isteklerinin tek geçidi. Okumalar ortak istemciden geçer (çerez + otomatik oturum yenileme); yazmalar önce CSRF
 * çerezini hazırlar ve aynı değeri `X-XSRF-TOKEN` başlığında gönderir (Gateway çift gönderim kuralı). Token hiçbir depoya
 * yazılmaz. Yazmalar bilinmeyen sonuçta (ağ kopması, 5xx) otomatik tekrarlanmaz; yalnız CSRF reddinde bir kez yeniden denenir.
 */
export type ContentPath = `/api/v1/content/${string}`;
/** Başka servislerin okuma amaçlı POST'u (User toplu profil) da Gateway CSRF kuralına tabidir. */
export type GatewayPath = `/api/v1/${string}`;

/** Okuma: ortak istemciden geçer (çerez + otomatik oturum yenileme); yanıt önbelleğe alınmaz. */
export function contentGet<T>(path: ContentPath, signal?: AbortSignal): Promise<T> {
  return apiRequest<T>(path, { signal, cache: "no-store", headers: { Accept: "application/json" } });
}

/**
 * CSRF belirteci: çerezde varsa o kullanılır; yoksa (ya da `forceRefresh` ile) CSRF ucu çağrılarak çerez yenilenir. Çerez
 * yine okunamazsa istek hiç gönderilmez.
 */
async function csrfToken(forceRefresh: boolean): Promise<string> {
  const existing = forceRefresh ? null : readCsrfCookie();
  if (existing) return existing;
  await apiRequest(CSRF_PATH, { cache: "no-store", headers: { Accept: "application/json" } });
  const token = readCsrfCookie();
  if (!token) throw new Error("CSRF_UNAVAILABLE");
  return token;
}

/**
 * Yazma isteği. Yalnız Gateway "CSRF_TOKEN_INVALID" (403) dediğinde belirteç yenilenip istek bir kez daha gönderilir;
 * sonucu belirsiz hatalarda (ağ kopması, 5xx) ve başka her hatada istek tekrarlanmaz, hata aynen yükselir.
 */
async function write<T>(path: GatewayPath, method: string, body: BodyInit | undefined, json: boolean, signal?: AbortSignal): Promise<T> {
  let forceRefresh = false;
  for (;;) {
    const headers: Record<string, string> = { Accept: "application/json", [CSRF_HEADER]: await csrfToken(forceRefresh) };
    if (json) headers["Content-Type"] = "application/json";
    try {
      return await apiRequest<T>(path, { method, body, headers, signal, cache: "no-store" });
    } catch (error) {
      if (!forceRefresh && error instanceof ApiHttpError && error.status === 403 && error.code === "CSRF_TOKEN_INVALID") {
        forceRefresh = true;
        continue;
      }
      throw error;
    }
  }
}

/** JSON gövdeli yazma (`payload` yoksa gövdesiz). Content, User ve Gateway yolları için ortak geçittir. */
export function contentSend<T>(path: GatewayPath, method: "POST" | "PUT" | "PATCH" | "DELETE", payload?: unknown, signal?: AbortSignal): Promise<T> {
  return write<T>(path, method, payload === undefined ? undefined : JSON.stringify(payload), payload !== undefined, signal);
}

/**
 * Görsel yükleme (`multipart/form-data`): `file` parçası ve isteğe bağlı `altTr`/`altEn` alanları. Alternatif metin URL'ye
 * değil gövdeye yazılır (erişim günlüklerine düşmez). Content-Type sınırını tarayıcı belirler.
 */
export function contentUpload<T>(path: ContentPath, file: File, alt: { altTr?: string; altEn?: string }, signal?: AbortSignal): Promise<T> {
  const form = new FormData();
  form.set("file", file);
  if (alt.altTr) form.set("altTr", alt.altTr);
  if (alt.altEn) form.set("altEn", alt.altEn);
  return write<T>(path, "POST", form, false, signal);
}
