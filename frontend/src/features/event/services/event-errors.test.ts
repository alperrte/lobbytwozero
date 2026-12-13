import { describe, expect, it } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import { errorKeyOf, invalidFieldsOf } from "./event-errors";

const error = (status: number, code?: string, fields?: string[]) => new ApiHttpError(status, { code, fields });

describe("errorKeyOf", () => {
  it("sunucu kodunu tercih eder (409/422/503 alt türleri)", () => {
    expect(errorKeyOf(error(409, "EVENT_FULL"), "join")).toBe("EVENT_FULL");
    expect(errorKeyOf(error(409, "GAME_IDENTITY_OPERATION_IN_PROGRESS"), "update")).toBe("GAME_IDENTITY_OPERATION_IN_PROGRESS");
    expect(errorKeyOf(error(503, "GAME_IDENTITY_COORDINATION_UNAVAILABLE"), "update")).toBe("GAME_IDENTITY_COORDINATION_UNAVAILABLE");
    expect(errorKeyOf(error(422, "CALENDAR_TOO_BUSY"), "calendar")).toBe("CALENDAR_TOO_BUSY");
  });

  it("kodsuz yanıtı işlem bağlamıyla anlamlandırır", () => {
    expect(errorKeyOf(error(403), "cancel")).toBe("forbiddenManage");
    expect(errorKeyOf(error(403), "participants")).toBe("forbiddenParticipants");
    expect(errorKeyOf(error(404), "leave")).toBe("notJoined");
    expect(errorKeyOf(error(422), "create")).toBe("gameUnavailable");
    expect(errorKeyOf(error(401))).toBe("unauthorized");
    expect(errorKeyOf(error(429))).toBe("rateLimited");
    expect(errorKeyOf(error(500))).toBe("server");
    expect(errorKeyOf(error(503))).toBe("unavailable");
    expect(errorKeyOf(new TypeError("fetch failed"))).toBe("network");
  });

  it("koleksiyon uçlarındaki sözleşme dışı 404'ü 'etkinlik bulunamadı' diye göstermez", () => {
    expect(errorKeyOf(error(404), "list")).toBe("notSupported");
    expect(errorKeyOf(error(404), "calendar")).toBe("notSupported");
    expect(errorKeyOf(error(404), "history")).toBe("notSupported");
    expect(errorKeyOf(error(405), "update")).toBe("notSupported");
    expect(errorKeyOf(error(501), "cancel")).toBe("notSupported");
    expect(errorKeyOf(error(404), "load")).toBe("notFound");
    expect(errorKeyOf(error(404), "poll")).toBe("pollNotFound");
  });

  it("kullanıcının alan yazmadığı takvim/geçmişte 400 genel hatadır", () => {
    expect(errorKeyOf(error(400), "calendar")).toBe("server");
    expect(errorKeyOf(error(400), "history")).toBe("server");
    expect(errorKeyOf(error(400), "create")).toBe("validation");
  });

  it("tanınmayan kod genel eşlemeye düşer", () => {
    expect(errorKeyOf(error(409, "SOMETHING_NEW"), "join")).toBe("conflict");
  });

  it("400 doğrulama alanlarını okur", () => {
    expect(invalidFieldsOf(error(400, undefined, ["title"]))).toEqual(["title"]);
    expect(invalidFieldsOf(new Error("x"))).toEqual([]);
  });
});
