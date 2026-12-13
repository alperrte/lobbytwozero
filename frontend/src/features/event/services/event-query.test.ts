import { describe, expect, it } from "vitest";
import { presetOf, presetRange } from "./event-query";

const today = new Date(2026, 11, 13);

describe("tarih hazır seçimleri", () => {
  it("bugün, bu hafta (Pazartesi–Pazar) ve bu ay gün aralığına çevrilir", () => {
    expect(presetRange("TODAY", today)).toEqual({ from: "2026-12-13", to: "2026-12-13" });
    expect(presetRange("WEEK", today)).toEqual({ from: "2026-12-07", to: "2026-12-13" });
    expect(presetRange("MONTH", today)).toEqual({ from: "2026-12-01", to: "2026-12-31" });
  });

  it("URL aralığı hazır seçime denk gelmiyorsa özel aralık sayılır", () => {
    expect(presetOf("", "", today)).toBe("");
    expect(presetOf("2026-12-01", "2026-12-31", today)).toBe("MONTH");
    expect(presetOf("2026-12-13", "2026-12-13", today)).toBe("TODAY");
    expect(presetOf("2026-12-02", "", today)).toBe("CUSTOM");
  });
});
