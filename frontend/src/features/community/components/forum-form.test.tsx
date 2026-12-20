import { act, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as api from "../services/community-api";
import type { Forum } from "../types/community.types";
import { ForumForm } from "./forums-screen";

vi.mock("@/shared/lib/i18n/navigation", () => ({ Link: () => null }));
vi.mock("../services/community-api", () => ({
  createForum: vi.fn(),
  fetchForums: vi.fn(),
  searchGames: vi.fn(),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const HADES = "0198a3c2-cccc-7d44-9a55-3f1c2b4d5e03";
const CELESTE = "0198a3c2-dddd-7d44-9a55-3f1c2b4d5e04";
const COVER = "https://cdn.example.test/hades.jpg";

const onCreated = vi.fn();
function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <ForumForm onCancel={() => {}} onCreated={onCreated} />
    </NextIntlClientProvider>
  );
}

async function pick(query: string, name: string) {
  const clear = screen.queryByRole("button", { name: "Kaldır" });
  if (clear) fireEvent.click(clear);
  fireEvent.change(screen.getByRole("searchbox"), { target: { value: query } });
  await act(async () => void vi.advanceTimersByTime(300));
  fireEvent.click(screen.getByRole("button", { name }));
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.clearAllMocks();
  vi.mocked(api.fetchGameCards).mockResolvedValue([]);
  vi.mocked(api.searchGames).mockImplementation(async (q: string) =>
    q.startsWith("had") ? [{ gameId: HADES, title: "Hades", coverUrl: COVER }] : [{ gameId: CELESTE, title: "Celeste", coverUrl: null }]
  );
});
afterEach(() => vi.useRealTimers());

const titleField = () => screen.getByLabelText("Başlık") as HTMLInputElement;
const submit = () => screen.getByRole("button", { name: "Forumu oluştur" });

describe("Forum oluşturma formu", () => {
  it("oyun alanı en üstte; adres kısaltması (slug) alanı yoktur; açıklama isteğe bağlıdır", () => {
    mount();
    const game = screen.getByLabelText("Oyun");
    expect(game.compareDocumentPosition(titleField()) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.queryByLabelText(/slug/i)).toBeNull();
    expect(screen.getByLabelText(/Açıklama/)).toBeInTheDocument();
    expect(screen.getByText(/isteğe bağlı/)).toBeInTheDocument();
  });

  it("oyun seçilmeden gönderilemez", () => {
    mount();
    fireEvent.change(titleField(), { target: { value: "Elle yazılmış" } });
    fireEvent.click(submit());
    expect(screen.getByText("Forum için bir oyun seç.")).toBeInTheDocument();
    expect(api.createForum).not.toHaveBeenCalled();
  });

  it("seçilen oyunun adı ve kapağı gösterilir; başlık '[Oyun Adı] Forumu' olarak dolar", async () => {
    const { container } = mount();
    await pick("had", "Hades");
    expect(container.querySelector(`img[src="${COVER}"]`)).not.toBeNull();
    expect(titleField()).toHaveValue("Hades Forumu");
    await pick("cel", "Celeste");
    expect(titleField()).toHaveValue("Celeste Forumu");
  });

  it("yönetici başlığı düzenleyebilir; sonraki oyun seçimi düzenlenen başlığı ezmez", async () => {
    mount();
    await pick("had", "Hades");
    fireEvent.change(titleField(), { target: { value: "Hades Tartışma" } });
    await pick("cel", "Celeste");
    expect(titleField()).toHaveValue("Hades Tartışma");
  });

  it("slug göndermeden oyun, başlık ve (doluysa) açıklama ile oluşturur", async () => {
    vi.mocked(api.createForum).mockResolvedValue({ id: "f1" } as Forum);
    mount();
    await pick("had", "Hades");
    fireEvent.change(screen.getByLabelText(/Açıklama/), { target: { value: "  Strateji ve yapı  " } });
    await act(async () => {
      fireEvent.click(submit());
    });
    expect(api.createForum).toHaveBeenCalledWith({ gameId: HADES, title: "Hades Forumu", description: "Strateji ve yapı" });
    expect(onCreated).toHaveBeenCalled();
  });

  it("aynı oyunun ikinci forumu (409) açıkça bildirilir; başka oyun seçilince uyarı kalkar", async () => {
    vi.mocked(api.createForum).mockRejectedValue(new ApiHttpError(409));
    mount();
    await pick("had", "Hades");
    await act(async () => {
      fireEvent.click(submit());
    });
    expect(screen.getByRole("alert")).toHaveTextContent("Bu oyunun zaten bir forumu var.");
    expect(submit()).toBeDisabled();
    expect(onCreated).not.toHaveBeenCalled();
    await pick("cel", "Celeste");
    expect(screen.queryByText(/zaten bir forumu var/)).toBeNull();
    expect(submit()).not.toBeDisabled();
  });
});
