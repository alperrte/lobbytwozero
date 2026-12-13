import { addDays, dayKey, parseDay, startOfWeek } from "./event-time";
import { isUuid } from "./event-api";
import { EVENT_PLATFORMS, EVENT_TYPES, type EventFilters, type EventPlatform, type EventType } from "../types/event.types";

export const SEARCH_MAX = 100;
export const EMPTY_FILTERS: EventFilters = { q: "", types: [], platforms: [], gameId: "", from: "", to: "" };

const pick = <T extends string>(values: string[], allowed: readonly T[]): T[] =>
  allowed.filter((value) => values.flatMap((item) => item.split(",")).includes(value));

/** URL → filtreler. Geçersiz değer yok sayılır (sunucuya 400 üretecek değer gönderilmez). */
export function parseFilters(params: URLSearchParams): EventFilters {
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  const validFrom = parseDay(from) ? from : "";
  const validTo = parseDay(to) && (!validFrom || to >= validFrom) ? to : "";
  return {
    q: (params.get("q") ?? "").slice(0, SEARCH_MAX),
    types: pick<EventType>(params.getAll("type"), EVENT_TYPES),
    platforms: pick<EventPlatform>(params.getAll("platform"), EVENT_PLATFORMS),
    gameId: isUuid(params.get("gameId")) ? (params.get("gameId") as string) : "",
    from: validFrom,
    to: validTo
  };
}

/** Filtreler → URL sorgusu (boş değerler yazılmaz). Takvim ekranı `q` taşımaz. */
export function filtersToSearch(filters: EventFilters, extra: Record<string, string> = {}): Record<string, string | string[]> {
  const query: Record<string, string | string[]> = {};
  if (filters.q.trim()) query.q = filters.q.trim();
  if (filters.types.length) query.type = filters.types;
  if (filters.platforms.length) query.platform = filters.platforms;
  if (filters.gameId) query.gameId = filters.gameId;
  if (filters.from) query.from = filters.from;
  if (filters.to) query.to = filters.to;
  for (const [key, value] of Object.entries(extra)) if (value) query[key] = value;
  return query;
}

/** Tarih filtresinin hazır seçimleri. Hepsi mevcut `from`/`to` gün aralığına çevrilir; sunucu sözleşmesi değişmez. */
export const DATE_PRESETS = ["TODAY", "WEEK", "MONTH"] as const;
export type DatePreset = "" | (typeof DATE_PRESETS)[number] | "CUSTOM";

export function presetRange(preset: (typeof DATE_PRESETS)[number], today: Date = new Date()): { from: string; to: string } {
  if (preset === "TODAY") return { from: dayKey(today), to: dayKey(today) };
  if (preset === "WEEK") {
    const monday = startOfWeek(today);
    return { from: dayKey(monday), to: dayKey(addDays(monday, 6)) };
  }
  return { from: dayKey(new Date(today.getFullYear(), today.getMonth(), 1)), to: dayKey(new Date(today.getFullYear(), today.getMonth() + 1, 0)) };
}

/** URL'deki aralık bir hazır seçime denk geliyorsa onu, değilse elle girilmiş aralık (`CUSTOM`) ya da boş döner. */
export function presetOf(from: string, to: string, today: Date = new Date()): DatePreset {
  if (!from && !to) return "";
  return DATE_PRESETS.find((preset) => {
    const range = presetRange(preset, today);
    return range.from === from && range.to === to;
  }) ?? "CUSTOM";
}

export function hasActiveFilters(filters: EventFilters): boolean {
  return Boolean(filters.q.trim() || filters.types.length || filters.platforms.length || filters.gameId || filters.from || filters.to);
}
