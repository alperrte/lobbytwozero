import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import type { ContentDetail } from "../types/content.types";
import * as api from "./content-api";
import { SaveFailure, isDirty, isoToLocal, localToIso, saveContent, textChange, type EditorBaseline, type EditorDraft } from "./content-save";

vi.mock("./content-api", () => ({
  createDraft: vi.fn(),
  updateText: vi.fn(),
  putTranslation: vi.fn(),
  deleteTranslation: vi.fn(),
  removeCampaign: vi.fn(),
  replaceCategories: vi.fn(),
  replaceSources: vi.fn(),
  replacePublicationDate: vi.fn(),
  linkGame: vi.fn(),
  unlinkGame: vi.fn(),
  deleteImage: vi.fn(),
  uploadImage: vi.fn(),
  linkEvent: vi.fn(),
  unlinkEvent: vi.fn(),
  scheduleCampaign: vi.fn(),
  publishContent: vi.fn(),
  featureContent: vi.fn(),
  fetchContent: vi.fn()
}));

const ID = "33333333-3333-4333-8333-333333333333";
const GAME = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";

function detail(patch: Partial<ContentDetail> = {}): ContentDetail {
  return {
    interaction: { upvoteCount: 0, downvoteCount: 0, score: 0, commentCount: 0, myVote: null },
    id: ID,
    authorId: "11111111-1111-4111-8111-111111111111",
    type: "NEWS",
    status: "DRAFT",
    locale: "tr",
    title: "Yama notları",
    summary: null,
    body: "Gövde metni burada.",
    images: [],
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
    gameId: null,
    categories: [],
    sources: [],
    sourcePublicationDate: null,
    featured: false,
    publishedAt: null,
    availableLocales: ["tr"],
    removedAt: null,
    removalReason: null,
    eventId: null,
    campaign: null,
    ...patch
  };
}

function draft(patch: Partial<EditorDraft> = {}): EditorDraft {
  return {
    type: "NEWS",
    defaultLocale: "tr",
    texts: { tr: { title: "Yama notları", summary: "", body: "Gövde metni burada." }, en: { title: "", summary: "", body: "" } },
    categories: [],
    sources: [],
    sourcePublicationDate: "",
    gameId: "",
    eventId: "",
    pendingImages: [],
    removedImageIds: [],
    campaign: { enabled: false, startsAt: "", endsAt: "" },
    ...patch
  };
}

const options = { isAdmin: false, publish: false, featureAfterPublish: false };

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.createDraft).mockResolvedValue(detail());
});

describe("saveContent", () => {
  it("yeni taslakta önce oluşturur; değişmeyen adımları çağırmaz", async () => {
    const id = await saveContent(draft(), null, options);
    expect(id).toBe(ID);
    expect(api.createDraft).toHaveBeenCalledWith({ type: "NEWS", locale: "tr", text: draft().texts.tr });
    expect(api.updateText).not.toHaveBeenCalled();
    expect(api.putTranslation).not.toHaveBeenCalled();
    expect(api.replaceCategories).not.toHaveBeenCalled();
    expect(api.publishContent).not.toHaveBeenCalled();
  });

  it("tek kaynak yayın tarihini içerik düzeyinde kaydeder", async () => {
    await saveContent(draft({ sourcePublicationDate: "2026-12-01" }), { detail: detail(), translation: null }, options);
    expect(api.replacePublicationDate).toHaveBeenCalledWith(ID, "2026-12-01");
    expect(api.replaceSources).not.toHaveBeenCalled();
  });

  it("düzenlemede yalnız değişen alanları gönderir ve sözleşme sırasını izler", async () => {
    const baseline: EditorBaseline = { detail: detail({ categories: ["CAMPAIGN", "PATCH"], campaign: { startsAt: null, endsAt: "2027-01-01T00:00:00Z", status: "ACTIVE" } }), translation: null };
    const calls: string[] = [];
    for (const name of ["updateText", "putTranslation", "removeCampaign", "replaceCategories", "linkGame", "publishContent", "featureContent"] as const) {
      vi.mocked(api[name]).mockImplementation(async () => {
        calls.push(name);
        return detail();
      });
    }
    await saveContent(
      draft({
        texts: { tr: { title: "Yama notları 2", summary: "", body: "Gövde metni burada." }, en: { title: "Patch notes", summary: "", body: "Body text is here for readers." } },
        categories: ["PATCH", "ESPORTS"],
        gameId: GAME
      }),
      baseline,
      { isAdmin: true, publish: true, featureAfterPublish: true }
    );
    expect(api.updateText).toHaveBeenCalledWith(ID, { title: "Yama notları 2" });
    expect(api.replaceCategories).toHaveBeenCalledWith(ID, ["PATCH", "ESPORTS"]);
    expect(calls).toEqual(["updateText", "putTranslation", "removeCampaign", "replaceCategories", "linkGame", "publishContent", "featureContent"]);
  });

  it("boşaltılan çeviriyi siler; yönetici olmayan kampanya ve etkinlik adımı atmaz", async () => {
    const baseline: EditorBaseline = { detail: detail({ availableLocales: ["tr", "en"] }), translation: { title: "Old", summary: "", body: "" } };
    await saveContent(draft({ eventId: GAME, campaign: { enabled: true, startsAt: "", endsAt: "2027-01-01T10:00" } }), baseline, options);
    expect(api.deleteTranslation).toHaveBeenCalledWith(ID, "en");
    expect(api.linkEvent).not.toHaveBeenCalled();
    expect(api.scheduleCampaign).not.toHaveBeenCalled();
  });

  it("görselleri siler/yükler ve her biri bitince bildirir", async () => {
    vi.mocked(api.uploadImage).mockResolvedValue({} as never);
    const file = new File(["x"], "a.png", { type: "image/png" });
    const onImageDone = vi.fn();
    await saveContent(
      draft({ removedImageIds: ["img-1"], pendingImages: [{ key: "p1", file, url: "blob:1", width: 10, height: 10, altTr: " Kapak ", altEn: "" }] }),
      { detail: detail(), translation: null },
      { ...options, onImageDone }
    );
    expect(api.deleteImage).toHaveBeenCalledWith(ID, "img-1");
    expect(api.uploadImage).toHaveBeenCalledWith(ID, file, { altTr: "Kapak", altEn: undefined });
    expect(onImageDone.mock.calls).toEqual([[{ deletedId: "img-1" }], [{ uploadedKey: "p1" }]]);
  });

  it("adım hatasında içerik kimliğini taşıyan SaveFailure fırlatır", async () => {
    vi.mocked(api.replaceCategories).mockRejectedValue(new ApiHttpError(409));
    const failure = await saveContent(draft({ categories: ["PATCH"] }), null, options).catch((error: unknown) => error);
    expect(failure).toBeInstanceOf(SaveFailure);
    expect(failure).toMatchObject({ step: "categories", contentId: ID, operation: "save" });
  });

  it("oluşturma hatasında kimlik yoktur", async () => {
    vi.mocked(api.createDraft).mockRejectedValue(new ApiHttpError(429, { retryAfterSeconds: 3600 }));
    const failure = await saveContent(draft(), null, options).catch((error: unknown) => error);
    expect(failure).toMatchObject({ step: "create", contentId: null, operation: "create" });
  });
});

describe("yardımcılar", () => {
  it("textChange yalnız değişen alanları döndürür", () => {
    expect(textChange({ title: "A", summary: "", body: "B" }, { title: "A ", summary: "Ö", body: "B" })).toEqual({ summary: "Ö" });
  });

  it("isDirty boş yeni formu temiz sayar, değişikliği yakalar", () => {
    expect(isDirty(draft({ texts: { tr: { title: "", summary: "", body: "" }, en: { title: "", summary: "", body: "" } } }), null)).toBe(false);
    const baseline: EditorBaseline = { detail: detail(), translation: null };
    expect(isDirty(draft(), baseline)).toBe(false);
    expect(isDirty(draft({ gameId: GAME }), baseline)).toBe(true);
  });

  it("yerel tarih ↔ ISO dönüşümü tutarlıdır", () => {
    const iso = localToIso("2026-12-31T23:59");
    expect(iso).not.toBeNull();
    expect(isoToLocal(iso)).toBe("2026-12-31T23:59");
    expect(localToIso("")).toBeNull();
    expect(isoToLocal(null)).toBe("");
  });
});
