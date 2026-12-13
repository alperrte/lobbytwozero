"use client";

import { useEffect, useState } from "react";

/** Dakikada bir güncellenen "şimdi": durum (yaklaşıyor/sürüyor/bitti) sayfa açıkken de doğru kalır. */
export function useNow(intervalMs = 60_000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(timer);
  }, [intervalMs]);
  return now;
}
