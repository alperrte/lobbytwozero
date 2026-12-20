"use client";

import { useRef, useState } from "react";

/** `run` sonucu: `ok: true` başarı; `skipped` true ise istek zaten sürdüğü için hiç başlatılmamıştır. */
export type ActionResult<R> = { ok: true; value: R } | { ok: false; skipped?: boolean };

/**
 * Tek uçuşlu eylem: bir istek sürerken aynı eylem tekrar tetiklenmez (çift tıklama, Enter tekrarı). Başarısız sonuç
 * `error` olarak kalır ve çağıran başarı mesajı göstermez; sonuç yalnız `ok: true` ise başarıdır.
 * Dönen `pending` düğmeleri devre dışı bırakmak, `error` hata mesajını göstermek (`errorKeyOf` ile) içindir.
 */
export function useAction<A extends unknown[], R>(action: (...args: A) => Promise<R>) {
  // `pending` durumu render için, `inFlight` ref'i ise aynı tıklamadaki ikinci çağrıyı anında engellemek için tutulur.
  const inFlight = useRef(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();

  async function run(...args: A): Promise<ActionResult<R>> {
    if (inFlight.current) return { ok: false, skipped: true };
    inFlight.current = true;
    setPending(true);
    setError(undefined);
    try {
      return { ok: true, value: await action(...args) };
    } catch (failure) {
      setError(failure);
      return { ok: false };
    } finally {
      inFlight.current = false;
      setPending(false);
    }
  }

  return { run, pending, error, clearError: () => setError(undefined) };
}
