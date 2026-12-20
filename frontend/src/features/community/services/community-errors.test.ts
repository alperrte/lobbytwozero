import { describe, expect, it } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import { errorKeyOf } from "./community-errors";

describe("errorKeyOf", () => {
  it("maps image moderation decisions", () => {
    expect(errorKeyOf(new ApiHttpError(422, { code: "IMAGE_REJECTED" }))).toBe("imageRejected");
    expect(errorKeyOf(new ApiHttpError(503, { code: "IMAGE_MODERATION_UNAVAILABLE" }))).toBe("moderationUnavailable");
  });
});
