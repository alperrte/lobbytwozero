"use client";

import { useRef, useState } from "react";

/** Eylem sonucu: başarıda değer, başarısızlıkta (ya da zaten sürüyorsa) yalnız `ok: false`; hata `error` durumunda tutulur. */
export type ActionResult<R> = { ok: true; value: R } | { ok: false };

/**
 * Tek uçuşlu eylem: istek sürerken aynı eylem yeniden tetiklenmez (çift tıklama, Enter tekrarı). Başarısız sonuç `error`
 * olarak kalır; çağıran yalnız `ok: true` iken başarı gösterir.
 */
export function useAction<A extends unknown[], R>(action: (...args: A) => Promise<R>) {
  // `inFlight` eşzamanlı çağrıyı senkron engeller; `pending` yalnız arayüzün yükleme durumu içindir.
  const inFlight = useRef(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();

  async function run(...args: A): Promise<ActionResult<R>> {
    // Bir önceki çağrı sürüyorsa yenisi hiç başlamaz (ref ile denetlenir; state güncellemesi gecikebileceği için yeterli değildir).
    if (inFlight.current) return { ok: false };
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

  // `pending` düğmeleri kilitler, `error` ekranda gösterilir; `clearError` diyalog kapanırken eski hatayı temizler.
  return { run, pending, error, clearError: () => setError(undefined) };
}
