import { beforeEach, describe, expect, it, vi } from "vitest";
import { apiRequest } from "@/shared/lib/api/client";
import * as http from "./event-http";
import { fetchGameCards, fetchMyParticipations, fetchUserCards, listEvents, listParams, safeAvatarUrl, toDetail, toPoll, toSummary, updateEvent } from "./event-api";
import { DELETED_ACCOUNT_ID } from "../types/event.types";

vi.mock("@/shared/lib/api/client", () => ({ apiUrl: (path: string) => `http://gateway.test${path}`, apiRequest: vi.fn() }));
vi.mock("./event-http", () => ({ eventGet: vi.fn(), eventSend: vi.fn() }));

const ID = "33333333-3333-4333-8333-333333333333";
const ORG = "11111111-1111-4111-8111-111111111111";
const GAME = "44444444-4444-4444-8444-444444444444";
const raw = {
  id: ID,
  organizerId: ORG,
  type: "TOURNAMENT",
  gameId: GAME,
  platforms: ["PC", "PS5", "XBOX"],
  title: "Kış turnuvası",
  startsAt: "2026-12-20T18:00:00Z",
  endsAt: "2026-12-20T21:00:00Z",
  status: "PLANNED",
  capacity: 16,
  participantCount: 4,
  remainingCapacity: 12,
  viewerParticipation: "ACTIVE",
  joinable: false
};

beforeEach(() => vi.clearAllMocks());

describe("güvenli ayrıştırma", () => {
  it("liste öğesini ayrıştırır; tanımsız platform düşer, alanlar korunur", () => {
    expect(toSummary(raw)).toEqual({ ...raw, platforms: ["PC", "XBOX"] });
  });

  it("silinmiş düzenleyici (null) ve sınırsız kapasite korunur; geçersiz öğe düşer", () => {
    const parsed = toSummary({ ...raw, organizerId: null, capacity: null, remainingCapacity: null, viewerParticipation: null });
    expect(parsed?.organizerId).toBeNull();
    expect(parsed?.capacity).toBeNull();
    expect(toSummary({ ...raw, type: "PARTY" })).toBeNull();
    expect(toSummary({ ...raw, startsAt: "dün" })).toBeNull();
  });

  it("detay açıklamayı taşır; geçersiz detay hata fırlatır", () => {
    expect(toDetail({ ...raw, description: "Kurallar", createdAt: "x", updatedAt: "y" }).description).toBe("Kurallar");
    expect(() => toDetail({})).toThrow("EVENT_RESPONSE_INVALID");
  });

  it("oylama sonuçları yokken null kalır (sayı uydurulmaz)", () => {
    const poll = toPoll({ eventId: ID, question: "Hangi harita?", options: [{ id: GAME, label: "A" }, { id: "bad", label: "B" }], myVoteOptionId: null, votingOpen: true, results: null });
    expect(poll.options).toEqual([{ id: GAME, label: "A" }]);
    expect(poll.results).toBeNull();
  });

  it("avatar yalnız kullanıcı medya yolu ya da https olabilir", () => {
    expect(safeAvatarUrl("/api/v1/user/media/0123456789abcdef0123456789abcdef-s.png")).toBe("http://gateway.test/api/v1/user/media/0123456789abcdef0123456789abcdef-s.png");
    expect(safeAvatarUrl("http://plain.example/a.png")).toBeNull();
    expect(safeAvatarUrl("javascript:alert(1)")).toBeNull();
  });
});

describe("istekler", () => {
  it("filtreleri sunucu sözleşmesindeki adlarla gönderir (çoklu tür/platform tekrarlanır)", () => {
    const params = listParams({ q: "  kış ", types: ["TOURNAMENT", "POLL"], platforms: ["PC"], gameId: GAME, from: "2026-12-01T00:00:00.000Z", page: 2, size: 20 });
    expect(params.toString()).toBe(`page=2&size=20&q=k%C4%B1%C5%9F&type=TOURNAMENT&type=POLL&platform=PC&gameId=${GAME}&from=2026-12-01T00%3A00%3A00.000Z`);
    expect(listParams({ gameId: "not-a-uuid" }).has("gameId")).toBe(false);
  });

  it("liste yanıtını sayfalama alanlarıyla okur", async () => {
    vi.mocked(http.eventGet).mockResolvedValue({ items: [raw, { bad: true }], page: 0, size: 20, totalItems: 1, totalPages: 1, hasNext: false });
    const page = await listEvents({});
    expect(http.eventGet).toHaveBeenCalledWith("/api/v1/event/events", undefined);
    expect(page.items).toHaveLength(1);
    expect(page.totalItems).toBe(1);
  });

  it("güncelleme `type` göndermez (sunucu 400 döner) ve tam gövdeyi PUT eder", async () => {
    vi.mocked(http.eventSend).mockResolvedValue({ ...raw, description: "d" });
    await updateEvent(ID, { type: "POLL", title: "t", description: "d", startsAt: "a", endsAt: "b" });
    expect(http.eventSend).toHaveBeenCalledWith(`/api/v1/event/events/${ID}`, "PUT", { title: "t", description: "d", startsAt: "a", endsAt: "b" }, undefined);
  });

  it("katılım geçmişi durum filtresiyle istenir ve kayıt durumunu korur", async () => {
    vi.mocked(http.eventGet).mockResolvedValue({ items: [{ participationId: GAME, status: "CANCELLED_BY_USER", joinedAt: "2026-12-01T00:00:00Z", cancelledAt: "2026-12-02T00:00:00Z", event: raw }], page: 0, totalItems: 1, hasNext: false });
    const page = await fetchMyParticipations("CANCELLED", 0);
    expect(http.eventGet).toHaveBeenCalledWith("/api/v1/event/me/participations?eventState=CANCELLED&page=0&size=20", undefined);
    expect(page.items[0].status).toBe("CANCELLED_BY_USER");
  });

  it("kullanıcı adları tek toplu istekle çözülür; silinmiş hesap ve tekrarlar gönderilmez", async () => {
    vi.mocked(http.eventSend).mockResolvedValue({ items: [{ userId: ORG, username: "nova", displayName: null, avatar: null }] });
    const cards = await fetchUserCards([ORG, ORG, DELETED_ACCOUNT_ID, "x"]);
    expect(http.eventSend).toHaveBeenCalledWith("/api/v1/user/profiles/batch", "POST", { userIds: [ORG] }, undefined);
    expect(cards).toEqual([{ userId: ORG, username: "nova", displayName: null, avatarUrl: null }]);
    await fetchUserCards([DELETED_ACCOUNT_ID]);
    expect(http.eventSend).toHaveBeenCalledTimes(1);
  });

  it("oyun kartları anonim toplu uçtan çerezsiz istenir (Gateway CSRF)", async () => {
    vi.mocked(apiRequest).mockResolvedValue({ items: [{ gameId: GAME, title: "Arena", coverUrl: "http://x/c.png" }] });
    const games = await fetchGameCards([GAME]);
    expect(vi.mocked(apiRequest).mock.calls[0][1]).toMatchObject({ method: "POST", credentials: "omit" });
    expect(games).toEqual([{ gameId: GAME, title: "Arena", coverUrl: null }]);
  });
});
