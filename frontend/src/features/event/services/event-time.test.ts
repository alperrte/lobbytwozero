import { describe, expect, it } from "vitest";
import { dayKey, dayRangeToIso, daysOf, isMultiDay, isoToLocal, localToIso, monthGrid, parseMonth, parseWeek, phaseOf, startOfWeek, weekSlots, weekSpans } from "./event-time";

const base = { startsAt: "2026-12-20T18:00:00Z", endsAt: "2026-12-20T21:00:00Z" };

describe("phaseOf", () => {
  it("saklanan durum ilerlemediği için zamandan hesaplar", () => {
    expect(phaseOf({ ...base, status: "PLANNED" }, Date.parse("2026-12-20T17:59:00Z"))).toBe("upcoming");
    expect(phaseOf({ ...base, status: "PLANNED" }, Date.parse("2026-12-20T18:00:00Z"))).toBe("ongoing");
    expect(phaseOf({ ...base, status: "PLANNED" }, Date.parse("2026-12-20T21:00:00Z"))).toBe("ended");
    expect(phaseOf({ ...base, status: "CANCELLED" }, Date.parse("2026-12-20T17:00:00Z"))).toBe("cancelled");
  });
});

describe("yerel zaman dönüşümleri", () => {
  it("yerel değer ↔ UTC gidiş-dönüş aynı kalır; geçersiz değer reddedilir", () => {
    const iso = localToIso("2026-12-20T20:30");
    expect(iso).not.toBeNull();
    expect(isoToLocal(iso as string)).toBe("2026-12-20T20:30");
    expect(localToIso("2026-02-30T10:00")).toBeNull();
    expect(localToIso("")).toBeNull();
  });

  it("filtre bitiş günü dahildir (ertesi günün başı gönderilir)", () => {
    const range = dayRangeToIso("2026-12-01", "2026-12-01");
    expect(Date.parse(range.to as string) - Date.parse(range.from as string)).toBe(24 * 3600 * 1000);
    expect(dayRangeToIso("", "bozuk")).toEqual({ from: undefined, to: undefined });
  });
});

describe("takvim ızgarası", () => {
  it("Pazartesi başlayan 42 gün üretir (62 günlük sınırın altında)", () => {
    const grid = monthGrid(2026, 11);
    expect(grid.days).toHaveLength(42);
    expect(grid.days[0].getDay()).toBe(1);
    expect(grid.days.some((day) => day.getMonth() === 11 && day.getDate() === 1)).toBe(true);
  });

  it("çok günlü etkinlik her gününde görünür; bitiş anı dışlanır", () => {
    const grid = monthGrid(2026, 11);
    const start = new Date(2026, 11, 10, 20, 0).toISOString();
    const end = new Date(2026, 11, 12, 0, 0).toISOString();
    expect(daysOf({ startsAt: start, endsAt: end }, grid.from, grid.to)).toEqual(["2026-12-10", "2026-12-11"]);
  });

  it("geçersiz ay parametresi bugünün ayına döner", () => {
    expect(parseMonth("2026-13", new Date(2026, 4, 3))).toEqual({ year: 2026, month: 4 });
    expect(parseMonth("2027-01")).toEqual({ year: 2027, month: 0 });
  });
});

describe("haftalık görünüm", () => {
  it("hafta Pazartesi başlar; geçersiz hafta parametresi bu haftaya döner", () => {
    expect(dayKey(startOfWeek(new Date(2026, 11, 13)))).toBe("2026-12-07");
    expect(dayKey(parseWeek("2026-12-17"))).toBe("2026-12-14");
    expect(dayKey(parseWeek("2026-02-30", new Date(2026, 11, 13)))).toBe("2026-12-07");
  });

  it("saatli etkinliği süreden bağımsız olarak başladığı gün ve saat satırına yerleştirir", () => {
    const at = (day: number, hour: number, minute = 0) => new Date(2026, 11, day, hour, minute).toISOString();
    const slots = weekSlots(
      [
        { id: "night", startsAt: at(18, 21), endsAt: at(19, 1) },
        { id: "long", startsAt: at(18, 21, 30), endsAt: at(19, 5) },
        { id: "short", startsAt: at(16, 9, 10), endsAt: at(16, 9, 40) },
        { id: "carry", startsAt: at(13, 23), endsAt: at(14, 2) },
        { id: "midnight", startsAt: at(15, 21), endsAt: at(16, 0) },
        { id: "next-week", startsAt: at(21, 10), endsAt: at(21, 11) }
      ],
      new Date(2026, 11, 14)
    );
    expect(slots.map((slot) => slot.item.id)).toEqual(["carry", "midnight", "short", "night", "long"]);
    const byId = Object.fromEntries(slots.map((slot) => [slot.item.id, slot]));
    expect(byId.carry).toMatchObject({ day: 0, hour: 0, startsBefore: true });
    expect(byId.midnight).toMatchObject({ day: 1, hour: 21, endsNextDay: false });
    expect(byId.short).toMatchObject({ day: 2, hour: 9, endsNextDay: false });
    // Aynı saatte çakışan iki etkinlik aynı hücrede alt alta durur.
    expect(byId.night).toMatchObject({ day: 4, hour: 21, endsNextDay: true });
    expect(byId.long).toMatchObject({ day: 4, hour: 21, endsNextDay: true });
  });
});

describe("weekSpans / isMultiDay", () => {
  const monday = new Date(2026, 11, 14);
  const at = (day: number, hour: number) => new Date(2026, 11, day, hour).toISOString();

  it("24 saat ve üstünü çok günlü sayar", () => {
    expect(isMultiDay({ startsAt: at(14, 10), endsAt: at(15, 10) })).toBe(true);
    expect(isMultiDay({ startsAt: at(14, 21), endsAt: at(15, 0) })).toBe(false);
  });

  it("haftaya kırpar, satırlara dağıtır ve taşmayı işaretler", () => {
    const spans = weekSpans(
      [
        { id: "a", startsAt: at(12, 5), endsAt: at(16, 23) },
        { id: "b", startsAt: at(15, 9), endsAt: at(18, 9) },
        { id: "c", startsAt: at(18, 10), endsAt: at(23, 10) }
      ],
      monday
    );
    const byId = Object.fromEntries(spans.map((span) => [span.item.id, span]));
    expect(byId.a).toMatchObject({ start: 0, end: 2, lane: 0, startsBefore: true, endsAfter: false });
    expect(byId.b).toMatchObject({ start: 1, end: 4, lane: 1 });
    expect(byId.c).toMatchObject({ start: 4, end: 6, lane: 0, endsAfter: true });
  });
});
