import { describe, expect, it } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import { checkDealImage, dealImageIssue, DEAL_IMAGE_MAX_BYTES } from "./deal-image";
import { dealDiscountPercent, hasDealPrice } from "./deal-price";

describe("checkDealImage", () => {
  it("accepts JPEG and PNG within the limit", () => {
    expect(checkDealImage({ type: "image/jpeg", size: 1000 })).toBeUndefined();
    expect(checkDealImage({ type: "image/png", size: DEAL_IMAGE_MAX_BYTES })).toBeUndefined();
  });
  it("rejects other types, empty and oversize files", () => {
    expect(checkDealImage({ type: "image/svg+xml", size: 10 })).toBe("type");
    expect(checkDealImage({ type: "image/webp", size: 10 })).toBe("type");
    expect(checkDealImage({ type: "image/png", size: 0 })).toBe("empty");
    expect(checkDealImage({ type: "image/png", size: DEAL_IMAGE_MAX_BYTES + 1 })).toBe("size");
  });
});

describe("dealImageIssue", () => {
  it("maps server problem codes and statuses to readable reasons", () => {
    expect(dealImageIssue(new ApiHttpError(413, { code: "IMAGE_TOO_LARGE" }))).toBe("size");
    expect(dealImageIssue(new ApiHttpError(415, { code: "IMAGE_UNSUPPORTED_TYPE" }))).toBe("type");
    expect(dealImageIssue(new ApiHttpError(422, { code: "IMAGE_REJECTED" }))).toBe("rejected");
    expect(dealImageIssue(new ApiHttpError(503, { code: "IMAGE_MODERATION_UNAVAILABLE" }))).toBe("unavailable");
    expect(dealImageIssue(new ApiHttpError(422, { code: "IMAGE_CORRUPT" }))).toBe("corrupt");
    expect(dealImageIssue(new ApiHttpError(422, { code: "IMAGE_DIMENSIONS_EXCEEDED" }))).toBe("dimensions");
    expect(dealImageIssue(new ApiHttpError(429))).toBe("limit");
    expect(dealImageIssue(new ApiHttpError(404))).toBe("gone");
    expect(dealImageIssue(new ApiHttpError(500))).toBe("generic");
    expect(dealImageIssue(new Error("network"))).toBe("generic");
  });
});

describe("dealDiscountPercent", () => {
  it("is computed only when both prices are valid and the new one is lower", () => {
    expect(dealDiscountPercent({ oldPrice: 200, newPrice: 150 })).toBe(25);
    expect(dealDiscountPercent({ oldPrice: null, newPrice: 150 })).toBeUndefined();
    expect(dealDiscountPercent({ oldPrice: 200, newPrice: null })).toBeUndefined();
    expect(dealDiscountPercent({ oldPrice: 100, newPrice: 100 })).toBeUndefined();
    expect(dealDiscountPercent({ oldPrice: 100, newPrice: 120 })).toBeUndefined();
    expect(dealDiscountPercent({ oldPrice: 100, newPrice: 0 })).toBeUndefined();
    expect(dealDiscountPercent({ oldPrice: 0, newPrice: 0 })).toBeUndefined();
  });
  it("never invents a price for posts without one", () => {
    expect(hasDealPrice({ oldPrice: null, newPrice: null })).toBe(false);
    expect(hasDealPrice({ oldPrice: null, newPrice: 0 })).toBe(false);
    expect(hasDealPrice({ oldPrice: null, newPrice: 10 })).toBe(true);
  });
});
