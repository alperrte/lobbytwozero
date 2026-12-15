import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as api from "../services/event-api";
import type { GameCard } from "../types/event.types";
import { GamePicker } from "./game-picker";

vi.mock("../services/event-api", () => ({
  searchGames: vi.fn(),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const GAME_ID = "44444444-4444-4444-8444-444444444444";
const game = (title: string): GameCard => ({ gameId: GAME_ID, title, coverUrl: null });

function renderPicker(props: Partial<Parameters<typeof GamePicker>[0]> = {}) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <GamePicker label="Oyun" value="" onChange={vi.fn()} {...props} />
    </NextIntlClientProvider>
  );
}

const box = () => screen.getByRole("searchbox", { name: "Oyun" });

describe("GamePicker", () => {
  beforeEach(() => {
    vi.mocked(api.searchGames).mockReset();
    vi.mocked(api.fetchGameCards).mockClear();
  });

  it("alan boşken katalog araması yapmaz", async () => {
    renderPicker();
    await new Promise((resolve) => setTimeout(resolve, 400));
    expect(api.searchGames).not.toHaveBeenCalled();
    expect(api.fetchGameCards).not.toHaveBeenCalled();
  });

  it("yazı bitince tek istek gönderir; aynı metin yeniden yazıldığında sonucu bellekten gösterir", async () => {
    vi.mocked(api.searchGames).mockResolvedValue([game("Counter Strike")]);
    renderPicker();

    fireEvent.change(box(), { target: { value: "c" } });
    fireEvent.change(box(), { target: { value: "co" } });
    fireEvent.change(box(), { target: { value: "cou" } });
    expect(await screen.findByRole("button", { name: "Counter Strike" })).toBeTruthy();
    expect(api.searchGames).toHaveBeenCalledTimes(1);
    expect(vi.mocked(api.searchGames).mock.calls[0][0]).toBe("cou");

    fireEvent.change(box(), { target: { value: "" } });
    fireEvent.change(box(), { target: { value: "COU" } });
    expect(screen.getByRole("button", { name: "Counter Strike" })).toBeTruthy();
    await new Promise((resolve) => setTimeout(resolve, 400));
    expect(api.searchGames).toHaveBeenCalledTimes(1);
  });

  it("eski aramanın geç gelen yanıtı yeni metnin sonucunun yerine geçmez", async () => {
    let resolveOld: (items: GameCard[]) => void = () => {};
    vi.mocked(api.searchGames).mockImplementation((q) =>
      q === "dea" ? new Promise<GameCard[]>((resolve) => (resolveOld = resolve)) : Promise.resolve([game("Deep Rock Galactic")])
    );
    renderPicker();

    fireEvent.change(box(), { target: { value: "dea" } });
    await waitFor(() => expect(api.searchGames).toHaveBeenCalledTimes(1));
    fireEvent.change(box(), { target: { value: "dee" } });
    expect(await screen.findByRole("button", { name: "Deep Rock Galactic" })).toBeTruthy();
    resolveOld([game("Dead Island")]);
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(screen.queryByRole("button", { name: "Dead Island" })).toBeNull();
  });

  it("seçili oyun üst bileşenden verildiğinde oyun kartını ayrıca istemez", async () => {
    renderPicker({ value: GAME_ID, selected: { state: "found", value: game("Deep Rock Galactic") } });
    expect(screen.getByText("Deep Rock Galactic")).toBeTruthy();
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(api.fetchGameCards).not.toHaveBeenCalled();
  });
});
