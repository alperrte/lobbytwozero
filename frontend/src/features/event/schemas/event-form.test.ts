import { describe, expect, it } from "vitest";
import { localToIso } from "../services/event-time";
import { constrainEnd, emptyDraft, endTimeFloor, nextStepAfter, toWriteBody, validateDraft, validatePoll, type EventDraft } from "./event-form";

const NOW = new Date(2026, 11, 13, 12, 0).getTime();
const draft: EventDraft = {
  ...emptyDraft,
  type: "TOURNAMENT",
  title: "Kış turnuvası",
  description: "Kurallar\nve ödüller",
  startsAt: "2026-12-20T20:00",
  endsAt: "2026-12-20T23:00"
};

describe("validateDraft", () => {
  it("geçerli taslakta sorun yoktur", () => {
    expect(validateDraft(draft, { mode: "create", now: NOW })).toEqual({});
  });

  it("sunucu kurallarını erken bildirir", () => {
    const issues = validateDraft(
      { ...draft, type: "", title: "a".repeat(121), description: "  ", startsAt: "2026-12-01T10:00", endsAt: "2026-12-01T09:00", capacity: "0" },
      { mode: "create", now: NOW }
    );
    expect(issues).toEqual({ type: "typeRequired", title: "titleTooLong", description: "descriptionRequired", startsAt: "startPast", endsAt: "endBeforeStart", capacity: "capacityInvalid" });
  });

  it("başlıkta kontrol karakteri, düzenlemede kayıtlı sayının altında kapasite reddedilir", () => {
    expect(validateDraft({ ...draft, title: "a\u0007b" }, { mode: "create", now: NOW }).title).toBe("titleInvalid");
    expect(validateDraft({ ...draft, capacity: "3" }, { mode: "edit", participantCount: 4, now: NOW }).capacity).toBe("capacityBelowParticipants");
    // Düzenlemede tür sorulmaz (sunucu `type` alanını reddeder).
    expect(validateDraft({ ...draft, type: "" }, { mode: "edit", now: NOW }).type).toBeUndefined();
  });
});

describe("bitiş saati kısıtı", () => {
  it("yalnız aynı günde başlangıç saatini taban alır", () => {
    expect(endTimeFloor("2026-12-25T06:10", "2026-12-25")).toBe("06:10");
    expect(endTimeFloor("2026-12-25T20:00", "2026-12-26")).toBeNull();
    expect(endTimeFloor("", "2026-12-25")).toBeNull();
    expect(nextStepAfter("06:10")).toBe("06:15");
    expect(nextStepAfter("06:07")).toBe("06:10");
    expect(nextStepAfter("23:55")).toBeNull();
  });

  it("aynı günde başlangıçtan önce/eşit bitişi ilk uygun adıma taşır, farklı günde dokunmaz", () => {
    expect(constrainEnd("2026-12-25T06:10", "2026-12-25T06:00")).toEqual({ endsAt: "2026-12-25T06:15", status: "moved" });
    expect(constrainEnd("2026-12-25T06:10", "2026-12-25T06:10")).toEqual({ endsAt: "2026-12-25T06:15", status: "moved" });
    expect(constrainEnd("2026-12-25T06:10", "2026-12-25T06:15")).toEqual({ endsAt: "2026-12-25T06:15", status: "ok" });
    expect(constrainEnd("2026-12-25T20:00", "2026-12-26T04:00")).toEqual({ endsAt: "2026-12-26T04:00", status: "ok" });
    expect(constrainEnd("2026-12-25T23:57", "2026-12-25T22:00")).toEqual({ endsAt: "2026-12-25T22:00", status: "noSlot" });
    expect(constrainEnd("2026-12-25T20:00", "")).toEqual({ endsAt: "", status: "ok" });
  });
});

describe("toWriteBody", () => {
  it("boş isteğe bağlı alanları göndermez; platformları sözlük sırasında yollar", () => {
    const body = toWriteBody({ ...draft, platforms: ["XBOX", "PC"], capacity: " 32 " }, "create");
    expect(body).toEqual({
      type: "TOURNAMENT",
      title: "Kış turnuvası",
      description: "Kurallar\nve ödüller",
      startsAt: localToIso("2026-12-20T20:00"),
      endsAt: localToIso("2026-12-20T23:00"),
      platforms: ["PC", "XBOX"],
      capacity: 32
    });
    expect(toWriteBody(draft, "edit")).not.toHaveProperty("type");
  });
});

describe("validatePoll", () => {
  it("boş satırları atar; sunucu gibi büyük/küçük harf ve boşluk farkını aynı sayar", () => {
    expect(validatePoll("Harita?", ["Dust", "", "Mirage"])).toEqual({ values: ["Dust", "Mirage"] });
    expect(validatePoll("Harita?", ["Dust  II", "dust ii"]).options).toBe("optionsNotUnique");
    expect(validatePoll("", ["A"]).question).toBe("questionRequired");
    expect(validatePoll("Q", ["A"]).options).toBe("optionsTooFew");
  });
});
