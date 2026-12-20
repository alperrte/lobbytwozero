import { act, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { useState } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as api from "../services/community-api";
import { GamePicker } from "./game-picker";

vi.mock("../services/community-api", () => ({ searchGames: vi.fn(), fetchGameCards: vi.fn() }));

const cover = "https://cdn.example.test/cover.jpg";

function Harness({ initial = "" }: { initial?: string }) {
  const [value, setValue] = useState(initial);
  return (
    <NextIntlClientProvider locale="tr" messages={tr}>
      <GamePicker id="game" label="Oyun ara" value={value} onChange={setValue} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.mocked(api.searchGames).mockReset();
  vi.mocked(api.fetchGameCards).mockReset();
});
afterEach(() => vi.useRealTimers());

describe("GamePicker", () => {
  it("aramayı 300 ms bekletir ve tek istek atar", async () => {
    vi.mocked(api.searchGames).mockResolvedValue([]);
    render(<Harness />);
    const box = screen.getByRole("searchbox");
    fireEvent.change(box, { target: { value: "y" } });
    fireEvent.change(box, { target: { value: "ye" } });
    fireEvent.change(box, { target: { value: "yel" } });
    await act(async () => void vi.advanceTimersByTime(299));
    expect(api.searchGames).not.toHaveBeenCalled();
    await act(async () => void vi.advanceTimersByTime(1));
    expect(api.searchGames).toHaveBeenCalledTimes(1);
    expect(vi.mocked(api.searchGames).mock.calls[0]?.[0]).toBe("yel");
  });

  it("seçilen oyunun gerçek adını ve kapağını toplu istek beklemeden gösterir", async () => {
    vi.mocked(api.searchGames).mockResolvedValue([{ gameId: "g-picked", title: "Y.E.L.L.", coverUrl: cover }]);
    vi.mocked(api.fetchGameCards).mockReturnValue(new Promise(() => {}));
    const { container } = render(<Harness />);
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "yell" } });
    await act(async () => void vi.advanceTimersByTime(300));
    fireEvent.click(screen.getByRole("button", { name: "Y.E.L.L." }));
    expect(screen.getByText("Y.E.L.L.")).toBeTruthy();
    expect(screen.queryByText(tr.Community.game.selected)).toBeNull();
    expect(container.querySelector(`img[src="${cover}"]`)).not.toBeNull();
    expect(api.fetchGameCards).not.toHaveBeenCalled();
  });

  it("kayıtlı oyun kimliğini (düzenleme/yenileme) toplu kart ucundan çözer", async () => {
    vi.mocked(api.fetchGameCards).mockResolvedValue([{ gameId: "g-saved", title: "Kayıtlı Oyun", coverUrl: null }]);
    render(<Harness initial="g-saved" />);
    expect(screen.getByText(tr.Community.game.selected)).toBeTruthy();
    await act(async () => {
      await Promise.resolve();
    });
    expect(api.fetchGameCards).toHaveBeenCalledWith(["g-saved"]);
    expect(screen.getByText("Kayıtlı Oyun")).toBeTruthy();
  });
});
