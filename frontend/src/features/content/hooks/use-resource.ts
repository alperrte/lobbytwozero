"use client";

import { useEffect, useEffectEvent, useState } from "react";
import { isAbort } from "../services/content-errors";

type Result<T> = { key: string; data?: T; error?: unknown };

/**
 * Tek kaynak okuma. `key` değişince eski veri görünmez; `null` anahtar isteği durdurur. Hata `error` olarak kalır ve çağıran
 * bulunamadı/yetkisiz durumlarını durum koduna göre ayırır. `initial` sunucuda okunmuş ilk değerdir (ikinci istek atılmaz).
 */
export function useResource<T>(key: string | null, fetcher: (signal: AbortSignal) => Promise<T>, initial?: T) {
  // `revision` yeniden yükleme içindir; sonuç, hangi anahtara ait olduğunu `key` ile taşır.
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<Result<T> | undefined>(() =>
    key !== null && initial !== undefined ? { key: `${key}#0`, data: initial } : undefined
  );
  // Efekt olayı: en güncel `fetcher` kullanılır ama efektin bağımlılığı olmaz (yalnız anahtar değişince istek atılır).
  const load = useEffectEvent(fetcher);
  const fullKey = key === null ? null : `${key}#${revision}`;
  // Sunucudan gelen ilk değer zaten bu anahtar için yüklüyse yeniden istenmez.
  const alreadyLoaded = useEffectEvent((target: string) => result?.key === target);

  useEffect(() => {
    if (fullKey === null) return;
    if (alreadyLoaded(fullKey)) return;
    // Temizlikte iptal ve `active` bayrağı, geç gelen eski yanıtın yeni anahtarın sonucunu ezmesini önler.
    const controller = new AbortController();
    let active = true;
    load(controller.signal).then(
      (data) => active && setResult({ key: fullKey, data }),
      (error: unknown) => {
        if (active && !isAbort(error)) setResult({ key: fullKey, error });
      }
    );
    return () => {
      active = false;
      controller.abort();
    };
  }, [fullKey]);

  // Başka anahtarın sonucu gösterilmez: anahtar değişince `loading` true olur.
  const current = fullKey !== null && result?.key === fullKey ? result : undefined;
  return {
    data: current?.data,
    error: current?.error,
    loading: fullKey !== null && !current,
    reload: () => setRevision((value) => value + 1),
    /** Sunucu yanıtıyla elde edilen yeni değeri (örn. güncellenen detay) yeniden istek atmadan yerleştirir. */
    set: (data: T) => setResult((previous) => (previous && previous.key === fullKey ? { key: previous.key, data } : previous))
  };
}
