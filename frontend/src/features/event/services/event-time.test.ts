import { describe, expect, it } from "vitest";
import { dayKey, dayRangeToIso, daysOf, isoToLocal, localToIso, monthGrid, parseMonth, parseWeek, phaseOf, startOfWeek } from "./event-time";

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
});
