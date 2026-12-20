import { beforeEach, describe, expect, it, vi } from "vitest";
import * as api from "./content-api";
import { matchGames, resetGameMatchCache } from "./game-match";

vi.mock("./content-api", () => ({ searchGames: vi.fn() }));

const search = vi.mocked(api.searchGames);
const game = (gameId: string) => ({ gameId }) as Awaited<ReturnType<typeof api.searchGames>>[number];

beforeEach(() => {
  vi.clearAllMocks();
  resetGameMatchCache();
});

describe("oyun adı eşleşmesi (birleşik arama)", () => {
  it("2 karakterden kısa aramada Game Service'e gidilmez", async () => {
    await expect(matchGames(" a ")).resolves.toEqual([]);
    expect(search).not.toHaveBeenCalled();
  });

  it("aynı arama (büyük/küçük harf ve boşluk farkı dahil) tek istek atar", async () => {
    search.mockResolvedValue([game("g1"), game("g2")]);
    const [first, second] = await Promise.all([matchGames("Elden Ring"), matchGames("  elden ring ")]);
    expect(first).toEqual(["g1", "g2"]);
    expect(second).toEqual(["g1", "g2"]);
    await matchGames("ELDEN RING");
    expect(search).toHaveBeenCalledTimes(1);
    expect(search).toHaveBeenCalledWith("Elden Ring");
  });

  it("Game Service hatası aramayı bozmaz (boş eşleşme) ve önbelleğe yazılmaz", async () => {
    search.mockRejectedValueOnce(new Error("503")).mockResolvedValueOnce([game("g9")]);
    await expect(matchGames("zelda")).resolves.toEqual([]);
    await expect(matchGames("zelda")).resolves.toEqual(["g9"]);
    expect(search).toHaveBeenCalledTimes(2);
  });

  it("iptal yalnız bekleyeni bırakır; eski yanıt yeni aramanın yerine geçmez", async () => {
    let finish: (value: ReturnType<typeof game>[]) => void = () => {};
    search.mockReturnValueOnce(new Promise((done) => (finish = done)));
    const controller = new AbortController();
    const stale = matchGames("hades", controller.signal);
    controller.abort();
    await expect(stale).rejects.toMatchObject({ name: "AbortError" });
    finish([game("h1")]);
    await expect(matchGames("hades")).resolves.toEqual(["h1"]);
    expect(search).toHaveBeenCalledTimes(1);
  });
});
