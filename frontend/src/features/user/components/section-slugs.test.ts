import { describe, expect, it } from "vitest";
import { sectionFromHash, sectionSlug } from "./section-slugs";

describe("bölüm çapaları", () => {
  it("Türkçe sayfada Türkçe ve ASCII, İngilizce sayfada İngilizce ad verir", () => {
    expect(sectionSlug("age", "tr")).toBe("yas");
    expect(sectionSlug("link-accounts", "tr")).toBe("hesap-bagla");
    expect(sectionSlug("prefs", "tr")).toBe("oyun-tercihleri");
    expect(sectionSlug("age", "en")).toBe("age");
    expect(sectionSlug("prefs", "en")).toBe("prefs");
  });

  it("iki dildeki adı da tanır; bilinmeyeni yok sayar", () => {
    expect(sectionFromHash("#age")).toBe("age");
    expect(sectionFromHash("#yas")).toBe("age");
    expect(sectionFromHash("gizlilik")).toBe("privacy");
    expect(sectionFromHash("#yaş")).toBeNull();
    expect(sectionFromHash("")).toBeNull();
  });
});
