import { beforeEach, describe, expect, it, vi } from "vitest";
import * as http from "./content-http";
import {
  clearContentVote,
  createComment,
  deleteComment,
  fetchCategories,
  fetchComments,
  fetchLatestDraft,
  resetCategoryCache,
  toInteraction,
  voteContent
} from "./content-api";

vi.mock("@/shared/lib/api/client", () => ({ apiUrl: (path: string) => `http://gateway.test${path}`, apiRequest: vi.fn() }));
vi.mock("./content-http", () => ({ contentGet: vi.fn(), contentSend: vi.fn(), contentUpload: vi.fn() }));

const ID = "33333333-3333-4333-8333-333333333333";
const COMMENT = "55555555-5555-4555-8555-555555555555";
const AUTHOR = "11111111-1111-4111-8111-111111111111";
const get = vi.mocked(http.contentGet);
const send = vi.mocked(http.contentSend);

beforeEach(() => {
  vi.clearAllMocks();
  resetCategoryCache();
});

describe("kategori kataloğu önbelleği", () => {
  it("aynı sayfada eşzamanlı çağrılar tek istek atar; oyun türü (GENRE) kabul edilir, bilinmeyen tür düşer", async () => {
    get.mockResolvedValue([
      { code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" },
      { code: "RPG", kind: "GENRE", nameTr: "Rol yapma", nameEn: "Role-playing" },
      { code: "X", kind: "SECRET", nameTr: "X", nameEn: "X" }
    ]);
    const [first, second] = await Promise.all([fetchCategories(), fetchCategories(new AbortController().signal)]);
    expect(get).toHaveBeenCalledTimes(1);
    expect(first.map((category) => category.code)).toEqual(["PC", "RPG"]);
    expect(second).toBe(first);
    await fetchCategories();
    expect(get).toHaveBeenCalledTimes(1);
  });

  it("hata önbelleğe yazılmaz; sonraki çağrı yeniden dener", async () => {
    get.mockRejectedValueOnce(new Error("ağ")).mockResolvedValueOnce([]);
    await expect(fetchCategories()).rejects.toThrow("ağ");
    await expect(fetchCategories()).resolves.toEqual([]);
    expect(get).toHaveBeenCalledTimes(2);
  });

  it("çağıranın iptali yalnız onu bırakır, ortak isteği bozmaz", async () => {
    let resolve: (value: unknown) => void = () => {};
    get.mockReturnValue(new Promise((done) => (resolve = done)) as never);
    const controller = new AbortController();
    const aborted = fetchCategories(controller.signal);
    const other = fetchCategories();
    controller.abort();
    await expect(aborted).rejects.toMatchObject({ name: "AbortError" });
    resolve([{ code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" }]);
    await expect(other).resolves.toHaveLength(1);
  });
});

describe("son taslak", () => {
  it("204 (gövdesiz) yanıtta null döner; tür sorguya yazılır", async () => {
    get.mockResolvedValue(undefined);
    await expect(fetchLatestDraft("NEWS")).resolves.toBeNull();
    expect(get).toHaveBeenCalledWith("/api/v1/content/me/contents/latest-draft?type=NEWS", undefined);
  });
});

describe("oy", () => {
  it("oy PUT ile gider, geri alma DELETE ile; skor yanıttan okunur", async () => {
    send.mockResolvedValueOnce({ contentId: ID, myVote: "UP", upvoteCount: 3, downvoteCount: 1, score: 2 });
    await expect(voteContent(ID, "UP")).resolves.toEqual({ contentId: ID, myVote: "UP", upvoteCount: 3, downvoteCount: 1, score: 2 });
    expect(send).toHaveBeenCalledWith(`/api/v1/content/contents/${ID}/vote`, "PUT", { vote: "UP" });

    send.mockResolvedValueOnce({ contentId: ID, myVote: null, upvoteCount: 2, downvoteCount: 1 });
    await expect(clearContentVote(ID)).resolves.toMatchObject({ myVote: null, score: 1 });
    expect(send).toHaveBeenLastCalledWith(`/api/v1/content/contents/${ID}/vote`, "DELETE");
  });

  it("geçersiz yanıt reddedilir", async () => {
    send.mockResolvedValue({ contentId: "x" });
    await expect(voteContent(ID, "DOWN")).rejects.toThrow("CONTENT_RESPONSE_INVALID");
  });

  it("etkileşim alanı eksikse sıfır kabul edilir; bilinmeyen oy yönü düşer", () => {
    expect(toInteraction(undefined)).toEqual({ upvoteCount: 0, downvoteCount: 0, score: 0, commentCount: 0, myVote: null });
    expect(toInteraction({ upvoteCount: 5, downvoteCount: 2, commentCount: 4, myVote: "SIDEWAYS" })).toEqual({
      upvoteCount: 5,
      downvoteCount: 2,
      score: 3,
      commentCount: 4,
      myVote: null
    });
  });
});

describe("yorumlar", () => {
  it("sayfa ve toplam yorum sayısı okunur; silinen yorumun metni ve yazarı gösterilmez", async () => {
    get.mockResolvedValue({
      items: [
        { id: COMMENT, contentId: ID, parentId: null, authorId: AUTHOR, body: "Güzel haber", status: "VISIBLE", createdAt: "2026-12-19T10:00:00Z" },
        { id: AUTHOR, contentId: ID, parentId: COMMENT, authorId: AUTHOR, body: "gizli", status: "DELETED", createdAt: "2026-12-19T10:01:00Z" },
        { id: "bozuk", contentId: ID, status: "VISIBLE", createdAt: "x" }
      ],
      nextCursor: "c2",
      commentCount: 7
    });
    const page = await fetchComments(ID, "c1");
    expect(get).toHaveBeenCalledWith(`/api/v1/content/contents/${ID}/comments?limit=50&cursor=c1`, undefined);
    expect(page.commentCount).toBe(7);
    expect(page.nextCursor).toBe("c2");
    expect(page.items).toHaveLength(2);
    expect(page.items[1]).toMatchObject({ status: "DELETED", body: null, authorId: null, parentId: COMMENT });
  });

  it("yanıt yalnız parentId ile gönderilir; silme kendi ucuna gider", async () => {
    send.mockResolvedValue({ id: COMMENT, contentId: ID, parentId: null, authorId: AUTHOR, body: "Merhaba", status: "VISIBLE", createdAt: "2026-12-19T10:00:00Z" });
    await createComment(ID, "Merhaba", null);
    expect(send).toHaveBeenLastCalledWith(`/api/v1/content/contents/${ID}/comments`, "POST", { body: "Merhaba" });
    await createComment(ID, "Yanıt", COMMENT);
    expect(send).toHaveBeenLastCalledWith(`/api/v1/content/contents/${ID}/comments`, "POST", { body: "Yanıt", parentId: COMMENT });
    send.mockResolvedValue(undefined);
    await deleteComment(ID, COMMENT);
    expect(send).toHaveBeenLastCalledWith(`/api/v1/content/contents/${ID}/comments/${COMMENT}`, "DELETE");
  });
});
