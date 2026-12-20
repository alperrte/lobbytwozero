import { beforeEach, describe, expect, it, vi } from "vitest";
import { fetchGameCards } from "./community-api";

const apiRequest = vi.fn();
vi.mock("@/shared/lib/api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("@/shared/lib/api/client")>();
  return { ...original, apiRequest: (...args: unknown[]) => apiRequest(...args) };
});

beforeEach(() => apiRequest.mockReset());

describe("fetchGameCards", () => {
  it("oyun kartlarını çerezsiz ister (çerezli POST Gateway'de CSRF_TOKEN_INVALID alır)", async () => {
    apiRequest.mockResolvedValueOnce({ items: [{ gameId: "g-1", title: "Oyun" }] });
    const cards = await fetchGameCards(["g-1", "g-1"]);
    expect(apiRequest).toHaveBeenCalledTimes(1);
    const [path, init] = apiRequest.mock.calls[0] as [string, RequestInit];
    expect(path).toBe("/api/v1/game/games/batch");
    expect(init.credentials).toBe("omit");
    expect(JSON.parse(String(init.body))).toEqual({ gameIds: ["g-1"] });
    expect(cards.map((card) => card.title)).toEqual(["Oyun"]);
  });

  it("boş listede istek atmaz", async () => {
    await expect(fetchGameCards([])).resolves.toEqual([]);
    expect(apiRequest).not.toHaveBeenCalled();
  });
});
