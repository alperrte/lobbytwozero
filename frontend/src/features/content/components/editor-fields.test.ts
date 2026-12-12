import { describe, expect, it } from "vitest";
import { toggleLinePrefix, wrapQuote } from "./editor-fields";

describe("düz metin araçları", () => {
  it("seçili satırlara madde işareti ekler, ikinci kez kaldırır", () => {
    const value = "giriş\nbir\niki\nson";
    const start = value.indexOf("bir");
    const end = value.indexOf("iki") + 3;
    const added = toggleLinePrefix(value, start, end, "bullet");
    expect(added.text).toBe("giriş\n• bir\n• iki\nson");
    const removed = toggleLinePrefix(added.text, added.start, added.end, "bullet");
    expect(removed.text).toBe(value);
  });

  it("numaralı liste dolu satırları sırayla numaralar, boş satırı korur", () => {
    const value = "a\n\nb";
    expect(toggleLinePrefix(value, 0, value.length, "numbered").text).toBe("1. a\n\n2. b");
  });

  it("imleç tek satırdayken yalnız o satırı değiştirir", () => {
    expect(toggleLinePrefix("x\ny", 2, 2, "bullet").text).toBe("x\n• y");
  });

  it("alıntı seçimi tırnak içine alır, seçimi korur", () => {
    const result = wrapQuote("dedi ki merhaba", 8, 15, "“", "”");
    expect(result.text).toBe("dedi ki “merhaba”");
    expect(result.text.slice(result.start, result.end)).toBe("merhaba");
  });
});
