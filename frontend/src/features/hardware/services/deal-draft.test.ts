import { afterEach, describe, expect, it, vi } from "vitest";
import { clearDealDraft, DEAL_DRAFT_KEY, DEAL_DRAFT_TTL_MS, isEmptyDraft, loadDealDraft, saveDealDraft } from "./deal-draft";

const base = { category: "HARDWARE", currency: "TRY", title: "RTX indirimi", body: "", sourceName: "", sourceUrl: "", oldPrice: "", newPrice: "", endsAt: "" } as const;

afterEach(() => {
  window.localStorage.clear();
  vi.restoreAllMocks();
});

describe("deal-draft", () => {
  it("boş taslağı kaydetmez ve mevcut kaydı siler", () => {
    expect(isEmptyDraft({ ...base, title: "  " })).toBe(true);
    saveDealDraft(base, 1000);
    expect(saveDealDraft({ ...base, title: "" }, 2000)).toBeUndefined();
    expect(window.localStorage.getItem(DEAL_DRAFT_KEY)).toBeNull();
  });

  it("kaydeder ve süre dolmadan geri yükler", () => {
    expect(saveDealDraft(base, 1000)).toBe(1000);
    expect(loadDealDraft(1000 + DEAL_DRAFT_TTL_MS)).toMatchObject({ title: "RTX indirimi", category: "HARDWARE", savedAt: 1000 });
  });

  it("süresi dolan taslağı siler", () => {
    saveDealDraft(base, 1000);
    expect(loadDealDraft(1001 + DEAL_DRAFT_TTL_MS)).toBeUndefined();
    expect(window.localStorage.getItem(DEAL_DRAFT_KEY)).toBeNull();
  });

  it("bozuk veya geçersiz biçimi siler", () => {
    for (const raw of ["{bozuk", "null", JSON.stringify({ ...base, savedAt: 1000, category: "YOK" }), JSON.stringify({ ...base, savedAt: 1000, title: 5 }), JSON.stringify({ ...base, savedAt: 9e15 })]) {
      window.localStorage.setItem(DEAL_DRAFT_KEY, raw);
      expect(loadDealDraft(2000)).toBeUndefined();
      expect(window.localStorage.getItem(DEAL_DRAFT_KEY)).toBeNull();
    }
  });

  it("depolama hata verirse sessizce çalışır", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => { throw new Error("quota"); });
    expect(saveDealDraft(base, 1000)).toBeUndefined();
    vi.spyOn(Storage.prototype, "removeItem").mockImplementation(() => { throw new Error("blocked"); });
    expect(clearDealDraft()).toBeUndefined();
  });
});
