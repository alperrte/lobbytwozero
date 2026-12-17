const UNITS: ReadonlyArray<readonly [Intl.RelativeTimeFormatUnit, number]> = [
  ["day", 86_400],
  ["hour", 3_600],
  ["minute", 60]
];

/** "3 dk önce", "yarın", "2 saat sonra". Bir dakikadan yakın farklar "şimdi" olur. `now` dışarıdan verilir (saf fonksiyon). */
export function relativeTime(at: string, locale: string, now: number): string {
  const seconds = Math.round((Date.parse(at) - now) / 1000);
  const formatter = new Intl.RelativeTimeFormat(locale, { numeric: "auto" });
  for (const [unit, size] of UNITS) {
    if (Math.abs(seconds) >= size) return formatter.format(Math.trunc(seconds / size), unit);
  }
  return formatter.format(0, "second");
}
