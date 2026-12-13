import type { EventStatus } from "../types/event.types";

/**
 * Zaman yardımcıları. Backend UTC saklar ve `status` zamanla ilerlemez (EVT-16 uygulanmadı): "yaklaşıyor / sürüyor / bitti"
 * ayrımı burada zamanlardan hesaplanır. Gün sınırları ve takvim kullanıcının yerel saat diliminde kurulur.
 */
export type EventPhase = "upcoming" | "ongoing" | "ended" | "cancelled";

export function phaseOf(event: { status: EventStatus; startsAt: string; endsAt: string }, now: number = Date.now()): EventPhase {
  if (event.status === "CANCELLED") return "cancelled";
  if (event.status === "COMPLETED" || now >= Date.parse(event.endsAt)) return "ended";
  if (now >= Date.parse(event.startsAt)) return "ongoing";
  return "upcoming";
}

const pad = (value: number) => String(value).padStart(2, "0");

/** Yerel takvim günü anahtarı (`yyyy-mm-dd`). */
export function dayKey(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

const DAY = /^(\d{4})-(\d{2})-(\d{2})$/;
const LOCAL = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/;

/** `yyyy-mm-dd` → o yerel günün başlangıcı (Date). Geçersizse `null`. */
export function parseDay(value: string): Date | null {
  const match = DAY.exec(value);
  if (!match) return null;
  const date = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  return dayKey(date) === value ? date : null;
}

export function addDays(date: Date, days: number): Date {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

/** Yerel `yyyy-mm-ddTHH:mm` → UTC ISO anı. Geçersizse `null`. */
export function localToIso(value: string): string | null {
  const match = LOCAL.exec(value);
  if (!match) return null;
  const [, y, m, d, h, min] = match.map(Number);
  const date = new Date(y, m - 1, d, h, min);
  if (date.getFullYear() !== y || date.getMonth() !== m - 1 || date.getDate() !== d || date.getHours() !== h) return null;
  return date.toISOString();
}

/** UTC ISO anı → yerel `yyyy-mm-ddTHH:mm` (düzenleme formunu doldurmak için). */
export function isoToLocal(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return `${dayKey(date)}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** Filtre gün aralığı → istek anları. `to` günü dahildir; istekte ertesi günün başı (yarı açık aralık) gönderilir. */
export function dayRangeToIso(from: string, to: string): { from?: string; to?: string } {
  const start = parseDay(from);
  const end = parseDay(to);
  return { from: start?.toISOString(), to: end ? addDays(end, 1).toISOString() : undefined };
}

/** Ay görünümü: Pazartesi ile başlayan 6 haftalık ızgara (42 gün ≤ 62 günlük takvim sınırı). */
export function monthGrid(year: number, month: number): { days: Date[]; from: Date; to: Date } {
  const first = new Date(year, month, 1);
  const offset = (first.getDay() + 6) % 7;
  const start = addDays(first, -offset);
  const days = Array.from({ length: 42 }, (_, index) => addDays(start, index));
  return { days, from: start, to: addDays(start, 42) };
}

/** Etkinliğin ızgaradaki yerel günleri (çok günlü etkinlik her gününde görünür). Bitiş anı dışlanır. */
export function daysOf(event: { startsAt: string; endsAt: string }, from: Date, to: Date): string[] {
  const start = new Date(Math.max(Date.parse(event.startsAt), from.getTime()));
  const end = new Date(Math.min(Date.parse(event.endsAt) - 1, to.getTime() - 1));
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || end < start) return [];
  const keys: string[] = [];
  for (let day = new Date(start.getFullYear(), start.getMonth(), start.getDate()); day <= end && keys.length < 62; day = addDays(day, 1)) {
    keys.push(dayKey(day));
  }
  return keys;
}

/** `?month=yyyy-mm` değeri; geçersizse bugünün ayı. */
export function parseMonth(value: string | null, today: Date = new Date()): { year: number; month: number } {
  const match = value ? /^(\d{4})-(\d{2})$/.exec(value) : null;
  if (match) {
    const year = Number(match[1]);
    const month = Number(match[2]) - 1;
    if (year >= 1970 && year <= 9999 && month >= 0 && month <= 11) return { year, month };
  }
  return { year: today.getFullYear(), month: today.getMonth() };
}

export function monthKey(year: number, month: number): string {
  const date = new Date(year, month, 1);
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`;
}

/** Haftanın Pazartesi'si (yerel gün başı). */
export function startOfWeek(date: Date): Date {
  return addDays(date, -((date.getDay() + 6) % 7));
}

/** `?week=yyyy-mm-dd` değeri → o haftanın Pazartesi'si; geçersizse bu hafta. */
export function parseWeek(value: string | null, today: Date = new Date()): Date {
  return startOfWeek((value ? parseDay(value) : null) ?? today);
}

const DAY_MINUTES = 24 * 60;

/**
 * Haftalık görünümde saatli (24 saatten kısa) etkinliğin kartı: başladığı gün (`day`, 0–6) ve saat satırı (`hour`). Kartın
 * yüksekliği süreye bağlı değildir; süre başlangıç–bitiş metniyle gösterilir. Gece yarısını geçen etkinlik başladığı günde kalır
 * (`endsNextDay`); önceki haftadan taşan etkinlik Pazartesi 00 satırına düşer (`startsBefore`).
 */
export type WeekSlot<T> = { item: T; day: number; hour: number; startsBefore: boolean; endsNextDay: boolean };

export function weekSlots<T extends { startsAt: string; endsAt: string }>(items: readonly T[], weekStart: Date): WeekSlot<T>[] {
  const from = weekStart.getTime();
  const to = addDays(weekStart, 7).getTime();
  return items
    .flatMap((item): WeekSlot<T>[] => {
      const start = Date.parse(item.startsAt);
      const end = Date.parse(item.endsAt);
      if (Number.isNaN(start) || Number.isNaN(end) || end <= from || start >= to) return [];
      if (start < from) return [{ item, day: 0, hour: 0, startsBefore: true, endsNextDay: false }];
      const begin = new Date(start);
      const day = new Date(begin.getFullYear(), begin.getMonth(), begin.getDate());
      return [{ item, day: Math.round((day.getTime() - from) / 86_400_000), hour: begin.getHours(), startsBefore: false, endsNextDay: end > addDays(day, 1).getTime() }];
    })
    .sort((a, b) => Date.parse(a.item.startsAt) - Date.parse(b.item.startsAt) || Date.parse(a.item.endsAt) - Date.parse(b.item.endsAt));
}

/** 24 saat ve üstü süren etkinlik haftalık görünümde saat ızgarasına değil, üstteki çok günlü şeride çizilir. */
export function isMultiDay(event: { startsAt: string; endsAt: string }): boolean {
  return Date.parse(event.endsAt) - Date.parse(event.startsAt) >= DAY_MINUTES * 60000;
}

/** Çok günlü şeritte bir etkinlik: haftanın `start`–`end` günleri (0–6, dahil), `lane` satırı; hafta dışına taşıyorsa ok işaretleri. */
export type WeekSpan<T> = { item: T; start: number; end: number; lane: number; startsBefore: boolean; endsAfter: boolean };

export function weekSpans<T extends { startsAt: string; endsAt: string }>(items: readonly T[], weekStart: Date): WeekSpan<T>[] {
  const weekEnd = addDays(weekStart, 7).getTime();
  const indexOf = (time: number) => {
    const date = new Date(time);
    const day = new Date(date.getFullYear(), date.getMonth(), date.getDate());
    return Math.round((day.getTime() - weekStart.getTime()) / 86_400_000);
  };
  const raw = items
    .flatMap((item) => {
      const start = Date.parse(item.startsAt);
      const end = Date.parse(item.endsAt);
      if (Number.isNaN(start) || Number.isNaN(end) || end <= weekStart.getTime() || start >= weekEnd) return [];
      return [{ item, start: Math.max(0, indexOf(start)), end: Math.min(6, indexOf(end - 1)), startsBefore: start < weekStart.getTime(), endsAfter: end > weekEnd }];
    })
    .sort((a, b) => a.start - b.start || b.end - a.end);
  const laneEnds: number[] = [];
  return raw.map((span) => {
    let lane = laneEnds.findIndex((end) => end < span.start);
    if (lane === -1) lane = laneEnds.push(-1) - 1;
    laneEnds[lane] = span.end;
    return { ...span, lane };
  });
}
