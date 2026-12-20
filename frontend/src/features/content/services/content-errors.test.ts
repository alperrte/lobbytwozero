import { describe, expect, it } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import { errorKeyOf, isAbort, retryAfterOf, statusOf } from "./content-errors";

describe("errorKeyOf", () => {
  it("maps image moderation decisions", () => {
    expect(errorKeyOf(new ApiHttpError(422, { code: "IMAGE_REJECTED" }))).toBe("imageRejected");
    expect(errorKeyOf(new ApiHttpError(503, { code: "IMAGE_MODERATION_UNAVAILABLE" }))).toBe("moderationUnavailable");
  });
  it("ağ hatası ve temel durum kodları", () => {
    expect(errorKeyOf(new TypeError("fetch failed"))).toBe("network");
    expect(errorKeyOf(new ApiHttpError(400))).toBe("validation");
    expect(errorKeyOf(new ApiHttpError(401))).toBe("unauthorized");
    expect(errorKeyOf(new ApiHttpError(403))).toBe("forbidden");
    expect(errorKeyOf(new ApiHttpError(404))).toBe("notFound");
    expect(errorKeyOf(new ApiHttpError(413))).toBe("tooLarge");
    expect(errorKeyOf(new ApiHttpError(415))).toBe("unsupportedMedia");
    expect(errorKeyOf(new ApiHttpError(500))).toBe("server");
  });

  it("409/422/503 alt türleri işlem bağlamından çıkarılır", () => {
    expect(errorKeyOf(new ApiHttpError(409), "create")).toBe("conflictCreate");
    expect(errorKeyOf(new ApiHttpError(409), "image")).toBe("imageLimit");
    expect(errorKeyOf(new ApiHttpError(409), "feature")).toBe("notPublished");
    expect(errorKeyOf(new ApiHttpError(409), "load")).toBe("conflict");
    expect(errorKeyOf(new ApiHttpError(422), "publish")).toBe("publishRules");
    expect(errorKeyOf(new ApiHttpError(422), "event")).toBe("eventNotLinkable");
    expect(errorKeyOf(new ApiHttpError(422), "game")).toBe("gameUnavailable");
    expect(errorKeyOf(new ApiHttpError(503), "event")).toBe("eventServiceDown");
    expect(errorKeyOf(new ApiHttpError(503), "image")).toBe("imageBusy");
    expect(errorKeyOf(new ApiHttpError(503), "load")).toBe("unavailable");
  });

  it("429: saatlik oluşturma kotası kısa süreli sınırdan ayrılır", () => {
    expect(errorKeyOf(new ApiHttpError(429, { retryAfterSeconds: 3600 }), "create")).toBe("quotaReached");
    expect(errorKeyOf(new ApiHttpError(429, { retryAfterSeconds: 30 }), "create")).toBe("rateLimited");
    expect(errorKeyOf(new ApiHttpError(429, { retryAfterSeconds: 3600 }), "save")).toBe("rateLimited");
  });

  it("yardımcılar", () => {
    expect(statusOf(new ApiHttpError(404))).toBe(404);
    expect(statusOf(new Error("x"))).toBe(0);
    expect(retryAfterOf(new ApiHttpError(429, { retryAfterSeconds: 12 }))).toBe(12);
    expect(isAbort(new DOMException("iptal", "AbortError"))).toBe(true);
    expect(isAbort(new Error("x"))).toBe(false);
  });
});
