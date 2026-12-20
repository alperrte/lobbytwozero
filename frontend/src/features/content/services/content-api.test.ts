import { beforeEach, describe, expect, it, vi } from "vitest";
import { apiRequest } from "@/shared/lib/api/client";
import * as http from "./content-http";
import { fetchAuthorCards, fetchFeed, fetchGameCards, imageSrc, safeAvatarUrl, toDetail, updateText } from "./content-api";
import { DELETED_ACCOUNT_ID } from "../types/content.types";

vi.mock("@/shared/lib/api/client", () => ({
  apiUrl: (path: string) => `http://gateway.test${path}`,
  apiRequest: vi.fn()
}));
vi.mock("./content-http", () => ({ contentGet: vi.fn(), contentSend: vi.fn(), contentUpload: vi.fn() }));

const ID = "33333333-3333-4333-8333-333333333333";
const IMG = "44444444-4444-4444-8444-444444444444";
const AUTHOR = "11111111-1111-4111-8111-111111111111";

beforeEach(() => vi.clearAllMocks());

describe("güvenli ayrıştırma", () => {
  it("görsel adresi yalnız content-service görsel yolu olabilir", () => {
    expect(imageSrc(`/api/v1/content/contents/${ID}/images/${IMG}`)).toBe(`http://gateway.test/api/v1/content/contents/${ID}/images/${IMG}`);
    expect(imageSrc("https://evil.example/x.png")).toBeNull();
    expect(imageSrc("javascript:alert(1)")).toBeNull();
  });

  it("detayı ayrıştırır: https olmayan kaynak, bilinmeyen dil ve geçersiz görsel düşer", () => {
    const parsed = toDetail({
      id: ID,
      authorId: AUTHOR,
      type: "NEWS",
      status: "PUBLISHED",
      locale: "en",
      title: "Patch",
      body: "Body",
      availableLocales: ["tr", "en", "de"],
      sources: [
        { title: "Güvenli", url: "https://ltz.example/a", date: "2026-12-01" },
        { title: "Kötü", url: "javascript:alert(1)" },
        { url: "http://insecure.example/b" }
      ],
      images: [
        { id: IMG, contentId: ID, width: 10, height: 10, sortOrder: 1, contentUrl: `/api/v1/content/contents/${ID}/images/${IMG}`, altTr: "Kapak", altEn: null },
        { id: "x", contentId: ID, contentUrl: "/elsewhere" }
      ],
      campaign: { endsAt: "2027-01-01T00:00:00Z", status: "ACTIVE" }
    });
    // Bağlantı isteğe bağlıdır (V201): adı olan kaynak https olmayan bağlantıyla gelirse bağlantısız gösterilir; ne adı ne
    // güvenli bağlantısı olan kaynak düşer. javascript:/http: adresleri hiçbir durumda bağlantı olarak kalmaz.
    expect(parsed.sources).toEqual([
      { title: "Güvenli", url: "https://ltz.example/a", date: "2026-12-01" },
      { title: "Kötü", url: null, date: null }
    ]);
    expect(parsed.sources.map((source) => source.url)).not.toContain("javascript:alert(1)");
    expect(parsed.availableLocales).toEqual(["tr", "en"]);
    expect(parsed.images).toHaveLength(1);
    expect(parsed.campaign).toEqual({ startsAt: null, endsAt: "2027-01-01T00:00:00Z", status: "ACTIVE" });
  });

  it("geçersiz yanıtı reddeder", () => {
    expect(() => toDetail({ id: "nope", type: "NEWS", status: "DRAFT", title: "x" })).toThrow("CONTENT_RESPONSE_INVALID");
  });

  it("kimliği eksik yazar silinmiş hesap sayılır; geçersiz kart düşer", async () => {
    vi.mocked(http.contentGet).mockResolvedValue({ items: [{ id: ID, type: "NEWS", title: "A", authorId: null }, { id: "bad" }], nextCursor: "c" });
    const page = await fetchFeed(new URLSearchParams({ locale: "tr" }));
    expect(page.items).toHaveLength(1);
    expect(page.items[0].authorId).toBe(DELETED_ACCOUNT_ID);
    expect(page.nextCursor).toBe("c");
  });

  it("avatar yalnız kullanıcı medya yolu ya da https olabilir", () => {
    expect(safeAvatarUrl("/api/v1/user/media/0123456789abcdef0123456789abcdef-s.jpg")).toBe("http://gateway.test/api/v1/user/media/0123456789abcdef0123456789abcdef-s.jpg");
    expect(safeAvatarUrl("https://cdn.example/a.png")).toBe("https://cdn.example/a.png");
    expect(safeAvatarUrl("http://cdn.example/a.png")).toBeNull();
    expect(safeAvatarUrl("/api/v1/other/x.png")).toBeNull();
  });
});

describe("istekler", () => {
  it("yazar kartları: benzersiz kimlik, silinmiş hesap User'a gönderilmez", async () => {
    vi.mocked(http.contentSend).mockResolvedValue({ items: [{ userId: AUTHOR, username: "nisa", displayName: null, avatar: null }] });
    const cards = await fetchAuthorCards([AUTHOR, AUTHOR, DELETED_ACCOUNT_ID, "bad"]);
    expect(http.contentSend).toHaveBeenCalledWith("/api/v1/user/profiles/batch", "POST", { userIds: [AUTHOR] }, undefined);
    expect(cards).toEqual([{ userId: AUTHOR, username: "nisa", displayName: null, avatarUrl: null }]);
  });

  it("yalnız silinmiş hesap varsa istek atılmaz", async () => {
    expect(await fetchAuthorCards([DELETED_ACCOUNT_ID])).toEqual([]);
    expect(http.contentSend).not.toHaveBeenCalled();
  });

  it("kısmi metin güncellemesi PATCH ile gider", async () => {
    vi.mocked(http.contentSend).mockResolvedValue({ id: ID, type: "NEWS", status: "DRAFT", title: "Yeni" });
    await updateText(ID, { title: "Yeni" });
    expect(http.contentSend).toHaveBeenCalledWith(`/api/v1/content/contents/${ID}`, "PATCH", { title: "Yeni" });
  });

  it("oyun kartları anonim istenir: çerez gönderilmez (Gateway CSRF 403 vermesin)", async () => {
    const GAME = "55555555-5555-4555-8555-555555555555";
    vi.mocked(apiRequest).mockResolvedValue({ items: [{ gameId: GAME, title: "Oyun", coverUrl: "http://insecure.example/c.png" }] });
    const cards = await fetchGameCards([GAME, GAME, "bad"]);
    expect(apiRequest).toHaveBeenCalledWith(
      "/api/v1/game/games/batch",
      expect.objectContaining({ method: "POST", credentials: "omit", body: JSON.stringify({ gameIds: [GAME] }) })
    );
    expect(cards).toEqual([{ gameId: GAME, title: "Oyun", coverUrl: null }]);
  });
});
