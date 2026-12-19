import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getProfileCards } from "@/features/user/services/profile-api";
import { useAuthorProfiles } from "./use-author-profiles";

vi.mock("@/features/user/services/profile-api", () => ({ getProfileCards: vi.fn() }));
const cards = vi.mocked(getProfileCards);

const A = "0b5d6f0e-1c2d-4e3f-8a9b-0c1d2e3f4a5b";
const B = "1c6e7a1f-2d3e-4f5a-9b0c-1d2e3f4a5b6c";
const card = (userId: string, displayName: string | null, username: string | null) => ({ userId, displayName, username, avatar: null });

beforeEach(() => { vi.clearAllMocks(); });

describe("useAuthorProfiles", () => {
  it("yazarları tekilleştirir ve sayfa başına TEK toplu istek yapar; haritayı küçük harfli kimlikle verir", async () => {
    cards.mockResolvedValue([card(A, "Ada", "ada"), card(B, null, "grace")]);
    const { result } = renderHook(() => useAuthorProfiles([A, B, A.toUpperCase(), B, null, undefined, "not-a-uuid"]));
    expect(result.current.resolved).toBe(false);
    await waitFor(() => expect(result.current.resolved).toBe(true));
    expect(cards).toHaveBeenCalledTimes(1);
    expect(cards.mock.calls[0][0]).toEqual([A, B].sort());
    expect(result.current.profiles.get(A)).toEqual({ userId: A, displayName: "Ada", username: "ada", avatarUrl: null });
    expect(result.current.profiles.get(B)?.username).toBe("grace");
  });

  it("aynı küme yeniden render edilince (yeni dizi, farklı sıra) yeniden istek üretmez", async () => {
    cards.mockResolvedValue([card(A, "Ada", "ada")]);
    const { result, rerender } = renderHook(({ ids }) => useAuthorProfiles(ids), { initialProps: { ids: [A, B] } });
    await waitFor(() => expect(result.current.resolved).toBe(true));
    rerender({ ids: [B, A, B] });
    await new Promise((done) => setTimeout(done, 10));
    expect(cards).toHaveBeenCalledTimes(1);
  });

  it("yanıtta olmayan kimlik haritada girişsiz kalır (gizli, engelli, silinmiş, yasaklı); kimlik sızmaz", async () => {
    cards.mockResolvedValue([card(A, "Ada", "ada")]);
    const { result } = renderHook(() => useAuthorProfiles([A, B]));
    await waitFor(() => expect(result.current.resolved).toBe(true));
    expect(result.current.profiles.has(B)).toBe(false);
    expect(JSON.stringify([...result.current.profiles.values()])).not.toContain(B);
  });

  it("istek hatasında çözülmüş sayılır, harita boştur", async () => {
    cards.mockRejectedValue(new Error("boom"));
    const { result } = renderHook(() => useAuthorProfiles([A]));
    await waitFor(() => expect(result.current.resolved).toBe(true));
    expect(result.current.profiles.size).toBe(0);
  });

  it("geçerli kimlik yoksa istek yapmaz ve hemen çözülmüş sayılır", () => {
    const { result } = renderHook(() => useAuthorProfiles([null, "x"]));
    expect(result.current.resolved).toBe(true);
    expect(result.current.profiles.size).toBe(0);
    expect(cards).not.toHaveBeenCalled();
  });

  it("50'den fazla kimliği 50'şerlik gruplara böler; bir grup düşerse diğer grubun kartları korunur", async () => {
    const ids = Array.from({ length: 60 }, (_, index) => `00000000-0000-4000-8000-${String(index).padStart(12, "0")}`);
    cards.mockImplementation(async (chunk) => { if (chunk.length === 50) return [card(chunk[0], "Birinci", null)]; throw new Error("down"); });
    const { result } = renderHook(() => useAuthorProfiles(ids));
    await waitFor(() => expect(result.current.resolved).toBe(true));
    expect(cards).toHaveBeenCalledTimes(2);
    expect(result.current.profiles.size).toBe(1);
  });
});
