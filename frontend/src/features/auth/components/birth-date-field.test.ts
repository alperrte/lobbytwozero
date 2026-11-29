import { describe, expect, it } from "vitest";
import { ageOn, toIsoDate } from "./birth-date-field";

const today = new Date(2026, 10, 30); // 30 Kasım 2026, yerel saat

describe("toIsoDate", () => {
  it("tam ve geçerli tarihi sıfır dolgulu YYYY-MM-DD yazar", () => {
    expect(toIsoDate({ day: "7", month: "5", year: "1990" }, today)).toBe("1990-05-07");
  });

  it("eksik parçada boş döner", () => {
    expect(toIsoDate({ day: "", month: "5", year: "1990" }, today)).toBe("");
    expect(toIsoDate({ day: "7", month: "", year: "1990" }, today)).toBe("");
    expect(toIsoDate({ day: "7", month: "5", year: "" }, today)).toBe("");
  });

  it("ayda olmayan günü (31 Nisan, artık olmayan yılda 29 Şubat) reddeder", () => {
    expect(toIsoDate({ day: "31", month: "4", year: "2000" }, today)).toBe("");
    expect(toIsoDate({ day: "29", month: "2", year: "2001" }, today)).toBe("");
    expect(toIsoDate({ day: "29", month: "2", year: "2000" }, today)).toBe("2000-02-29");
  });

  it("gelecekteki tarihi reddeder", () => {
    expect(toIsoDate({ day: "1", month: "12", year: "2026" }, today)).toBe("");
  });
});

describe("ageOn", () => {
  it("doğum günü geçmişse tam yılı verir", () => {
    expect(ageOn(today, 2008, 11, 30)).toBe(18);
  });

  it("doğum günü henüz gelmemişse bir eksik verir", () => {
    expect(ageOn(today, 2008, 12, 1)).toBe(17);
  });
});
