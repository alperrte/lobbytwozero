import { describe, expect, it } from "vitest";
import {
  LIMITS,
  hasIssues,
  isBlankText,
  isSafeHttpsUrl,
  searchIssue,
  todayIso,
  validateAltText,
  validateCampaign,
  validateSource,
  validateText
} from "./content.schema";

const text = (title: string, body = "", summary = "") => ({ title, summary, body });

describe("validateText", () => {
  it("taslakta yalnız başlık zorunludur", () => {
    expect(validateText(text(""), { forPublish: false, required: true })).toEqual({ title: "required" });
    expect(validateText(text("Kısa"), { forPublish: false, required: true })).toEqual({});
  });

  it("yayında başlık ≥ 5 ve gövde ≥ 30 karakter ister (baş/son boşluk sayılmaz)", () => {
    const issues = validateText(text("  Dört  ", "   kısa gövde   "), { forPublish: true, required: true });
    expect(issues).toEqual({ title: "tooShortForPublish", body: "tooShortForPublish" });
    expect(validateText(text("Beş k", "x".repeat(LIMITS.publishBodyMin)), { forPublish: true, required: true })).toEqual({});
  });

  it("sınırları sunucuyla aynı uygular", () => {
    const issues = validateText(
      { title: "a".repeat(LIMITS.title + 1), summary: "s".repeat(LIMITS.summary + 1), body: "b".repeat(LIMITS.body + 1) },
      { forPublish: false, required: true }
    );
    expect(issues).toEqual({ title: "tooLong", summary: "tooLong", body: "tooLong" });
  });

  it("başlıkta satır sonu yasak, gövdede serbesttir", () => {
    expect(validateText(text("Satır\nsonu", "ilk\n\nikinci\tsekme"), { forPublish: false, required: true })).toEqual({ title: "control" });
    expect(validateText(text("Başlık", "zil\u0007karakteri"), { forPublish: false, required: true })).toEqual({ body: "control" });
  });

  it("boş çeviri doğrulanmaz; kısmen dolu çeviride başlık zorunludur", () => {
    expect(validateText(text(""), { forPublish: true, required: false })).toEqual({});
    expect(validateText(text("", "gövde"), { forPublish: false, required: false })).toEqual({ title: "required" });
  });

  it("hasIssues ve isBlankText", () => {
    expect(hasIssues({})).toBe(false);
    expect(hasIssues({ title: "required" })).toBe(true);
    expect(isBlankText(text("  ", " ", ""))).toBe(true);
    expect(isBlankText(text("a"))).toBe(false);
  });
});

describe("kaynak doğrulaması", () => {
  it("yalnız güvenli https bağlantısını kabul eder", () => {
    expect(isSafeHttpsUrl("https://ltz.example/haber")).toBe(true);
    for (const value of ["http://ltz.example", "javascript:alert(1)", "https://user:pass@ltz.example", "https:// boşluk.com", "ftp://x"]) {
      expect(isSafeHttpsUrl(value)).toBe(false);
    }
  });

  it("boş kaynağı ve bağlantısız kaynağı kabul eder; girilen bağlantıyı ve tarihi denetler", () => {
    expect(validateSource({ key: "k", title: "", url: "" })).toEqual({});
    expect(validateSource({ key: "k", title: "Kaynak", url: "" })).toEqual({});
    expect(validateSource({ key: "k", title: "", url: "https://x.com" })).toEqual({});
    expect(validateSource({ key: "k", title: "Kaynak", url: "http://x.com" })).toEqual({ url: "invalidUrl" });
    expect(validateSource({ key: "k", title: "Kaynak", url: "https://x.com" })).toEqual({});
  });

  it("todayIso yerel günü yyyy-mm-dd yazar", () => {
    expect(todayIso(new Date(2026, 0, 5, 23, 30))).toBe("2026-01-05");
  });
});

describe("validateCampaign", () => {
  const now = new Date("2026-12-11T10:00:00");
  it("bitiş zorunlu ve gelecekte olmalı", () => {
    expect(validateCampaign("", "", now)).toEqual({ endsAt: "required" });
    expect(validateCampaign("", "2026-12-10T10:00", now)).toEqual({ endsAt: "past" });
  });
  it("başlangıç bitişten önce olmalı", () => {
    expect(validateCampaign("2026-12-20T10:00", "2026-12-15T10:00", now)).toEqual({ startsAt: "afterEnd" });
    expect(validateCampaign("2026-12-12T10:00", "2026-12-15T10:00", now)).toEqual({});
  });
});

describe("alt metin ve arama", () => {
  it("alt metin en çok 300 karakter ve tek satırdır", () => {
    expect(validateAltText("a".repeat(LIMITS.altText))).toBeUndefined();
    expect(validateAltText("a".repeat(LIMITS.altText + 1))).toBe("tooLong");
    expect(validateAltText("iki\nsatır")).toBe("control");
  });
  it("arama boş ya da 2–100 karakter", () => {
    expect(searchIssue("")).toBeUndefined();
    expect(searchIssue(" a ")).toBe("tooShort");
    expect(searchIssue("ab")).toBeUndefined();
    expect(searchIssue("a".repeat(101))).toBe("tooLong");
  });
});
