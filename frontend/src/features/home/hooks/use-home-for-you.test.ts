import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { useHomeForYou } from "./use-home-for-you";

const api = vi.hoisted(() => ({
  getConsent: vi.fn(),
  listRuns: vi.fn(),
  getRun: vi.fn()
}));

vi.mock("@/features/recommendation/services/enrichment-api", () => ({ enrichmentApi: { getConsent: api.getConsent } }));
vi.mock("@/features/recommendation/services/recommendation-api", () => ({
  recommendationApi: { listRuns: api.listRuns, getRun: api.getRun }
}));

const item = (gameId: string, rank: number) => ({ itemId: `i-${gameId}`, gameId, rank, score: 1 });

beforeEach(() => {
  vi.resetAllMocks();
  api.getConsent.mockResolvedValue({ recommendation: true });
});

describe("useHomeForYou", () => {
  it("rıza kapalıyken öneri uçlarına hiç istek atmaz", async () => {
    api.getConsent.mockResolvedValue({ recommendation: false });
    const { result } = renderHook(() => useHomeForYou());

    await waitFor(() => expect(result.current.status).toBe("invite"));
    expect(api.listRuns).not.toHaveBeenCalled();
    expect(api.getRun).not.toHaveBeenCalled();
  });

  it("kayıtlı öneri çalışması yoksa davet eder", async () => {
    api.listRuns.mockResolvedValue({ items: [] });
    const { result } = renderHook(() => useHomeForYou());

    await waitFor(() => expect(result.current.status).toBe("invite"));
    expect(api.getRun).not.toHaveBeenCalled();
  });

  it("çalışmanın öğelerini sıraya göre dizer ve 10 ile sınırlar", async () => {
    api.listRuns.mockResolvedValue({ items: [{ runId: "r1" }] });
    api.getRun.mockResolvedValue({ items: Array.from({ length: 12 }, (_, index) => item(`g${index}`, 12 - index)) });
    const { result } = renderHook(() => useHomeForYou());

    await waitFor(() => expect(result.current.status).toBe("ready"));
    expect(api.listRuns).toHaveBeenCalledWith({ size: 1 }, expect.any(AbortSignal));
    const state = result.current as { status: "ready"; gameIds: string[] };
    expect(state.gameIds).toHaveLength(10);
    expect(state.gameIds[0]).toBe("g11");
  });

  it("çalışma boş öğe içeriyorsa davet eder", async () => {
    api.listRuns.mockResolvedValue({ items: [{ runId: "r1" }] });
    api.getRun.mockResolvedValue({ items: [] });
    const { result } = renderHook(() => useHomeForYou());

    await waitFor(() => expect(result.current.status).toBe("invite"));
  });

  it("istek hatasında failed döner", async () => {
    api.getConsent.mockRejectedValue(new Error("ağ hatası"));
    const { result } = renderHook(() => useHomeForYou());

    await waitFor(() => expect(result.current.status).toBe("failed"));
  });
});
