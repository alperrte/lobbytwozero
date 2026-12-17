import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { loadLibraryResource, mutateLibrary } from "../services/library-api";
import { LibraryFavoriteButton } from "./library-favorite-button";

const mocks = vi.hoisted(() => ({ status: "authenticated" }));
vi.mock("@/features/auth", () => ({ useSession: () => ({ status: mocks.status, me: mocks.status === "authenticated" ? { accountId: "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e66" } : null }) }));
vi.mock("../services/library-api", () => ({ libraryApi: {}, loadLibraryResource: vi.fn(), mutateLibrary: vi.fn() }));
const load = vi.mocked(loadLibraryResource);
const mutate = vi.mocked(mutateLibrary);
const gameId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
let favorite = false;

function mount() { return render(<NextIntlClientProvider locale="tr" messages={tr}><LibraryFavoriteButton gameId={gameId} /></NextIntlClientProvider>); }

beforeEach(() => {
  vi.clearAllMocks();
  mocks.status = "authenticated";
  favorite = false;
  load.mockImplementation(async () => ({ gameId, inCollection: favorite, favorite, completed: false }));
  mutate.mockImplementation(async (action) => { if (action.kind === "favorite") favorite = action.enabled; return undefined; });
});

describe("Oyun sayfası favori yıldızı", () => {
  it("misafire hiçbir şey çizmez ve Library'yi çağırmaz", () => {
    mocks.status = "guest";
    const view = mount();
    expect(view.container).toBeEmptyDOMElement();
    expect(load).not.toHaveBeenCalled();
  });

  it("kütüphaneye eklemeden favoriye alır: tek PUT favori eylemi, durum sunucudan yeniden okunur", async () => {
    mount();
    const star = await screen.findByRole("button", { name: "Favoriye ekle" });
    await waitFor(() => expect(star).toBeEnabled());
    expect(star).toHaveAttribute("aria-pressed", "false");
    fireEvent.click(star);
    await waitFor(() => expect(mutate).toHaveBeenCalledExactlyOnceWith({ kind: "favorite", gameId, enabled: true }, expect.any(AbortSignal)));
    const pressed = await screen.findByRole("button", { name: "Favoriden çıkar" });
    expect(pressed).toHaveAttribute("aria-pressed", "true");
    expect(mutate.mock.calls.some(([action]) => action.kind === "add")).toBe(false);
  });

  it("favoriyken tıklayınca favoriden çıkarır", async () => {
    favorite = true;
    mount();
    const star = await screen.findByRole("button", { name: "Favoriden çıkar" });
    fireEvent.click(star);
    await waitFor(() => expect(mutate).toHaveBeenCalledWith({ kind: "favorite", gameId, enabled: false }, expect.any(AbortSignal)));
    expect(await screen.findByRole("button", { name: "Favoriye ekle" })).toHaveAttribute("aria-pressed", "false");
  });

  it("hata sessiz geçilmez ve durum sunucudan yeniden okunur", async () => {
    mutate.mockRejectedValue(new ApiHttpError(503));
    mount();
    const star = await screen.findByRole("button", { name: "Favoriye ekle" });
    await waitFor(() => expect(star).toBeEnabled());
    fireEvent.click(star);
    expect(await screen.findByRole("alert")).toHaveTextContent("Favori durumu güncellenemedi");
    expect(screen.getByRole("button", { name: "Favoriye ekle" })).toHaveAttribute("aria-pressed", "false");
  });

  it("durum okunamazsa düğme kapalı kalır ve hata gösterilir", async () => {
    load.mockRejectedValue(new ApiHttpError(503));
    mount();
    expect(await screen.findByRole("alert")).toBeVisible();
    expect(screen.getByRole("button", { name: "Favoriye ekle" })).toBeDisabled();
  });
});
