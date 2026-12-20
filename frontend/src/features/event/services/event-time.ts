import type { EventStatus, ParticipationStatus } from "../types/event.types";

/**
 * Zaman yardımcıları. Backend UTC saklar ve `status` zamanla ilerlemez (EVT-16 uygulanmadı): "yaklaşıyor / sürüyor / bitti"
 * ayrımı burada zamanlardan hesaplanır. Gün sınırları ve takvim kullanıcının yerel saat diliminde kurulur.
 */
export type EventPhase = "upcoming" | "ongoing" | "ended" | "cancelled";

/** İptale öncelik verir. Diğer durumlarda başlangıç ve bitiş anlarını ekranın ortak saatiyle karşılaştırır. */
export function phaseOf(event: { status: EventStatus; startsAt: string; endsAt: string }, now: number = Date.now()): EventPhase {
  if (event.status === "CANCELLED") return "cancelled";
  if (event.status === "COMPLETED" || now >= Date.parse(event.endsAt)) return "ended";
  if (now >= Date.parse(event.startsAt)) return "ongoing";
  return "upcoming";
}

/** Etkin kayıt sahibi, etkinlik sürerken de ayrılabilir. Bitişten sonra sunucu EVENT_NOT_OPEN döner. */
export function canLeaveEvent(status: ParticipationStatus | null, phase: EventPhase): boolean {
  return status === "ACTIVE" && (phase === "upcoming" || phase === "ongoing");
}

export const DAYS_PER_WEEK = 7;
export const MONTH_GRID_WEEKS = 6;
const MONTH_GRID_DAYS = DAYS_PER_WEEK * MONTH_GRID_WEEKS;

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

/** Yerel takvimde gün ekler. Saat değişimi olan günlerin tam 24 saat sürdüğünü varsaymaz. */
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
  const start = startOfWeek(first);
  const days = Array.from({ length: MONTH_GRID_DAYS }, (_, index) => addDays(start, index));
  return { days, from: start, to: addDays(start, MONTH_GRID_DAYS) };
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

/** Sıfır tabanlı ayı URL için iki basamaklı takvim ayına dönüştürür. */
export function monthKey(year: number, month: number): string {
  const date = new Date(year, month, 1);
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`;
}

/** Haftanın Pazartesi'si (yerel gün başı). */
export function startOfWeek(date: Date): Date {
  return addDays(date, -((date.getDay() + DAYS_PER_WEEK - 1) % DAYS_PER_WEEK));
}

/** `?week=yyyy-mm-dd` değeri → o haftanın Pazartesi'si; geçersizse bu hafta. */
export function parseWeek(value: string | null, today: Date = new Date()): Date {
  return startOfWeek((value ? parseDay(value) : null) ?? today);
}
