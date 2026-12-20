"use client";

import { useRef, useState } from "react";

type ActionResult<R> = { ok: true; value: R } | { ok: false; skipped?: boolean };

/**
 * Tek uçuşlu eylem: istek sürerken aynı eylem yeniden tetiklenmez (çift tıklama, Enter tekrarı). Başarısız sonuç `error`
 * olarak kalır; çağıran yalnız `ok: true` iken başarı gösterir.
 */
export function useAction<A extends unknown[], R>(action: (...args: A) => Promise<R>) {
  const inFlight = useRef(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();

  /** React bekleme durumunu ekrana yansıtmadan gelen ikinci tıklamayı da engeller. */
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
