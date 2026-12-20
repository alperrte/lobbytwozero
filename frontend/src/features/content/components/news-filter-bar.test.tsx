import { act, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { EMPTY_FILTERS } from "../services/content-query";
import type { Category, FeedFilters } from "../types/content.types";
import { NewsFilterBar, SEARCH_DEBOUNCE_MS } from "./news-filter-bar";

vi.mock("../hooks/use-directory", () => ({ useGames: () => () => ({ state: "found", value: { title: "Hades" } }) }));

const GAME = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const CATEGORIES: Category[] = [
  { code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" },
  { code: "PATCH", kind: "TOPIC", nameTr: "Yama", nameEn: "Patch" },
  { code: "RPG", kind: "GENRE", nameTr: "Rol yapma", nameEn: "Role-playing" }
];
const onChange = vi.fn();

function mount(filters: FeedFilters = EMPTY_FILTERS) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <NewsFilterBar filters={filters} categories={CATEGORIES} onChange={onChange} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.useFakeTimers();
});
afterEach(() => vi.useRealTimers());

describe("NewsFilterBar (birleşik arama ve süzgeçler)", () => {
  it("tek arama kutusu vardır; ayrı oyun arama alanı ve tür/kampanya süzgeci yoktur", () => {
    mount();
    expect(screen.getAllByRole("searchbox")).toHaveLength(1);
    expect(screen.getByRole("searchbox", { name: "Haberlerde ara" })).toHaveAttribute("placeholder", "Haber, oyun adı ya da kategori ara");
    expect(screen.queryByText(/Oyun Ara/i)).not.toBeInTheDocument();
    expect(screen.queryByText("Tüm türler")).not.toBeInTheDocument();
    expect(screen.queryByText("Tüm kampanyalar")).not.toBeInTheDocument();
  });

  it("dönem varsayılanı \"Tüm Zamanlar\"dır", () => {
    mount();
    expect(screen.getByRole("combobox", { name: "Tarih" })).toHaveTextContent("Tüm Zamanlar");
  });

  it("arama her tuşta değil, bekleme süresinden sonra bir kez uygulanır; geçersiz arama uygulanmaz", () => {
    mount();
    const box = screen.getByRole("searchbox");
    fireEvent.change(box, { target: { value: "e" } });
    expect(screen.getByText("Arama en az 2 karakter olmalı.")).toBeInTheDocument();
    fireEvent.change(box, { target: { value: "eld" } });
    fireEvent.change(box, { target: { value: "elden ring " } });
    act(() => vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 1));
    expect(onChange).not.toHaveBeenCalled();
    act(() => vi.advanceTimersByTime(1));
    expect(onChange).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledWith({ ...EMPTY_FILTERS, q: "elden ring" });
  });

  it("arama, çoklu kategori, dönem ve oyun birlikte etiket olarak görünür; her biri ayrı kaldırılır", () => {
    const filters: FeedFilters = { q: "zelda", categories: ["PC", "RPG"], gameId: GAME, period: "week", eventId: "" };
    mount(filters);
    const chips = screen.getByRole("group", { name: "Etkin filtreler" });
    expect(chips).toHaveTextContent("Arama: zelda");
    expect(chips).toHaveTextContent("PC");
    expect(chips).toHaveTextContent("Rol yapma");
    expect(chips).toHaveTextContent("Son 7 gün");
    expect(chips).toHaveTextContent("Oyun: Hades");

    fireEvent.click(screen.getByRole("button", { name: "PC filtresini kaldır" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...filters, categories: ["RPG"] });
    fireEvent.click(screen.getByRole("button", { name: "Arama: zelda filtresini kaldır" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...filters, q: "" });
    fireEvent.click(screen.getByRole("button", { name: "Son 7 gün filtresini kaldır" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...filters, period: "" });
    fireEvent.click(screen.getByRole("button", { name: "Tümünü temizle" }));
    expect(onChange).toHaveBeenLastCalledWith(EMPTY_FILTERS);
  });

  it("süzgeç yokken etiket satırı çizilmez", () => {
    mount();
    expect(screen.queryByRole("group", { name: "Etkin filtreler" })).not.toBeInTheDocument();
  });
});
