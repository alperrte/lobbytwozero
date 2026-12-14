import { describe, expect, it } from "vitest";
import { setMessageDraft, takeMessageDraft } from "./draft";

describe("message draft", () => {
  it("alıcıya özel hazır metin bir kez okunur", () => {
    setMessageDraft("ABC", "selam");
    expect(takeMessageDraft("def")).toBeNull();
    expect(takeMessageDraft("abc")).toBe("selam");
    expect(takeMessageDraft("abc")).toBeNull();
  });
});
