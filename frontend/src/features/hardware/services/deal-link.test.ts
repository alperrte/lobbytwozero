import { describe, expect, it } from "vitest";
import { dealLinkImage, dealLinkText } from "./deal-link";

describe("Bağlantı önizlemesi dönüşümleri", () => {
  it("metinden < ve > karakterlerini çıkarır, sınırlar; boş değer boş kalır", () => {
    expect(dealLinkText(" <b>RTX</b> indirimi ", 20)).toBe("bRTX/b indirimi");
    expect(dealLinkText("abcdef", 3)).toBe("abc");
    expect(dealLinkText(null, 10)).toBe("");
  });
  it("geçerli görseli dosyaya çevirir; bozuk, boş veya desteklenmeyen görseli almaz", () => {
    const file = dealLinkImage({ mimeType: "image/png", base64: btoa("png") });
    expect(file?.type).toBe("image/png");
    expect(file?.name).toBe("kampanya.png");
    expect(dealLinkImage({ mimeType: "image/jpeg", base64: btoa("jpg") })?.name).toBe("kampanya.jpg");
    expect(dealLinkImage({ mimeType: "image/png", base64: "*" })).toBeUndefined();
    expect(dealLinkImage({ mimeType: "image/png", base64: "" })).toBeUndefined();
    expect(dealLinkImage({ mimeType: "image/svg+xml", base64: btoa("svg") })).toBeUndefined();
    expect(dealLinkImage(null)).toBeUndefined();
  });
});
