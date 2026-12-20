/**
 * Arayüzün ayrıca ele aldığı HTTP durum kodları. Sayı yerine adıyla yazılır ki kontrol okunur olsun
 * (`error.status === HTTP_STATUS.CONFLICT`).
 */
export const HTTP_STATUS = {
  /** Yanıt başarılı geldi ama gövdesi beklenen biçimde değil; istemci bu durumda da `ApiHttpError` üretir. */
  OK: 200,
  BAD_REQUEST: 400,
  UNAUTHORIZED: 401,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
  CONFLICT: 409,
  PAYLOAD_TOO_LARGE: 413,
  UNSUPPORTED_MEDIA_TYPE: 415,
  TOO_MANY_REQUESTS: 429,
  SERVICE_UNAVAILABLE: 503
} as const;
