import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, describe, expect, it, vi } from "vitest";
import messages from "@/shared/lib/i18n/messages/tr.json";
import english from "@/shared/lib/i18n/messages/en.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { loadGameResource, publishEasterEgg } from "../services/game-api";
import { GameModules } from "./game-modules";

vi.mock("../services/game-api", async (original) => ({ ...await original<typeof import("../services/game-api")>(), loadGameResource: vi.fn(), publishEasterEgg: vi.fn() }));
vi.mock("@/features/performance", () => ({ GameExperiences: ({ gameId }: { gameId: string }) => <p>performans:{gameId}</p> }));
const load = vi.mocked(loadGameResource);
const gameId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const contentId = "0198a3c2-9999-7d44-9a55-3f1c2b4d5e66";
function mount() {
  render(<NextIntlClientProvider locale="tr" messages={messages}><GameModules gameId={gameId} /></NextIntlClientProvider>);
}
afterEach(() => vi.resetAllMocks());

describe("Oyun modülleri", () => {
  it.each(["EMPTY", "UNSUPPORTED", "PENDING", "UNAVAILABLE"] as const)("Steam durumunu gösterir: %s", async (syncState) => {
    load.mockResolvedValueOnce({ kind: "achievements", syncState, items: [], totalElements: 0, page: 0, size: 20 });
    mount();
    await screen.findByText(messages.Game.achievementSync[syncState]);
    expect(screen.queryByText(messages.Game.emptyModule)).toBeNull();
  });

  it("önbellekteki Steam başarımını gösterirken gizli açıklamayı saklar", async () => {
    load.mockResolvedValueOnce({ kind: "achievements", syncState: "STALE", totalElements: 1, page: 0, size: 20,
      items: [{ id: contentId, title: "Secret", titleTr: "Gizli", description: "Spoiler", hidden: true, globalPercent: 25 }] });
    mount();
    await screen.findByText("Gizli");
    expect(screen.getByText(messages.Game.achievementSync.STALE)).toBeInTheDocument();
    expect(screen.getByText(messages.Game.hiddenAchievement)).toBeInTheDocument();
    expect(screen.queryByText("Spoiler")).toBeNull();
  });

  it("İngilizce ekranda kaynak metnini ve global yüzdeyi biçimlendirir", async () => {
    load.mockResolvedValueOnce({ kind: "achievements", syncState: "AVAILABLE", totalElements: 1, page: 0, size: 20,
      items: [{ id: contentId, title: "First", titleTr: "İlk", description: "Description", globalPercent: 12.5 }] });
    render(<NextIntlClientProvider locale="en" messages={english}><GameModules gameId={gameId} /></NextIntlClientProvider>);
    await screen.findByText("First");
    expect(screen.getByText("Unlocked by 12.5% of players")).toBeInTheDocument();
    expect(screen.getByText("Description")).toBeInTheDocument();
  });

  it("Easter Egg başlığını ve özeti açıklama düğmesine kadar gizler", async () => {
    load.mockResolvedValueOnce({ kind: "achievements", items: [], totalElements: 0, page: 0, size: 20 });
    mount();
    await screen.findByText(messages.Game.emptyModule);
    const item = { id: contentId, gameId, type: "EASTER_EGGS", title: "Secret location", excerpt: "Clue" };
    load.mockResolvedValueOnce({ kind: "community", items: [item], totalElements: 1, page: 0, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: messages.Game.types.EASTER_EGGS }));
    const reveal = await screen.findByRole("button", { name: messages.Game.easterEgg.reveal });
    expect(screen.queryByText("Secret location")).toBeNull();
    expect(screen.queryByText("Clue")).toBeNull();
    expect(screen.queryByRole("img", { name: messages.Game.easterEgg.image })).toBeNull();
    load.mockResolvedValueOnce({ ...item, body: "Clue\n\nSource: https://example.org/source", publishedAt: "2026-12-14T00:00:00Z",
      images: [
        { id: gameId, contentUrl: `/api/v1/community/posts/${contentId}/images/${gameId}` },
        { id: contentId, contentUrl: "https://untrusted.invalid/image" },
      ] });
    fireEvent.click(reveal);
    await screen.findByText("Secret location");
    expect(screen.getByRole("link", { name: messages.Game.easterEgg.source })).toHaveAttribute("href", "https://example.org/source");
    const image = screen.getByRole("img", { name: messages.Game.easterEgg.image });
    expect(image).toHaveAttribute("src", expect.stringContaining(`/api/v1/community/posts/${contentId}/images/${gameId}`));
    fireEvent.error(image);
    expect(screen.getByText(messages.Game.easterEgg.imageUnavailable)).toBeInTheDocument();
  });

  it("paylaşım formunu pencerede açar, hata durumunda metni korur ve başarıda listeyi yeniler", async () => {
    const labels = messages.Game.easterEgg;
    const date = "2026-12-14T00:00:00Z";
    const publish = vi.mocked(publishEasterEgg);
    publish.mockRejectedValueOnce(new ApiHttpError(403)).mockResolvedValueOnce({
      id: contentId, authorId: gameId, gameId, forumId: null, category: "GENERAL", contentType: "EASTER_EGGS",
      title: "Gizli keşif", body: "Keşif açıklaması", status: "VISIBLE", createdAt: date, updatedAt: date,
    });
    load.mockResolvedValueOnce({ kind: "achievements", items: [], totalElements: 0, page: 0, size: 20 });
    load.mockResolvedValue({ kind: "community", items: [], totalElements: 0, page: 0, size: 20 });
    mount();
    await screen.findByText(messages.Game.emptyModule);
    fireEvent.click(screen.getByRole("button", { name: messages.Game.types.EASTER_EGGS }));
    await screen.findByText(labels.empty);
    expect(screen.queryByLabelText(labels.title)).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: labels.add }));
    const dialog = within(screen.getByRole("dialog", { name: labels.add }));
    fireEvent.change(dialog.getByLabelText(labels.title), { target: { value: "Gizli keşif" } });
    fireEvent.change(dialog.getByLabelText(labels.description), { target: { value: "Keşif açıklaması" } });
    fireEvent.change(dialog.getByLabelText(labels.source), { target: { value: "https://example.org/source" } });
    fireEvent.click(dialog.getByRole("button", { name: labels.publish }));
    expect(await dialog.findByRole("alert")).toHaveTextContent(labels.unauthorized);
    expect(dialog.getByLabelText(labels.description)).toHaveValue("Keşif açıklaması");

    const listLoads = load.mock.calls.length;
    fireEvent.click(dialog.getByRole("button", { name: labels.publish }));
    await screen.findByText(labels.published);
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(publish).toHaveBeenLastCalledWith(gameId, "Gizli keşif", "Keşif açıklaması", "https://example.org/source");
    await waitFor(() => expect(load).toHaveBeenCalledTimes(listLoads + 1));
  });

  it("Community listesini, sayfalamasını ve düz metin detayını gösterir", async () => {
    load.mockResolvedValueOnce({ kind: "achievements", items: [], totalElements: 0, page: 0, size: 20 });
    mount();
    await screen.findByText(messages.Game.emptyModule);
    load.mockResolvedValueOnce({ kind: "community", items: [{ id: contentId, gameId, type: "GUIDES", title: "<b>Rehber</b>", excerpt: "İlk adım", authorId: gameId, publishedAt: "2026-11-05T10:00:00Z", updatedAt: "2026-11-05T10:00:00Z" }], totalElements: 21, page: 0, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: "Rehberler" }));
    await screen.findByRole("button", { name: "<b>Rehber</b>" });
    expect(document.querySelector("b")).toBeNull();
    load.mockResolvedValueOnce({ id: contentId, gameId, type: "GUIDES", title: "Rehber", excerpt: "İlk adım", authorId: gameId, publishedAt: "2026-11-05T10:00:00Z", updatedAt: "2026-11-05T10:00:00Z", body: "<script>alert(1)</script>", likeCount: 2, commentCount: 1, likedByMe: false });
    fireEvent.click(screen.getByRole("button", { name: "<b>Rehber</b>" }));
    await screen.findByText("<script>alert(1)</script>");
    expect(document.querySelector("article script")).toBeNull();
    load.mockResolvedValueOnce({ kind: "community", items: [], totalElements: 21, page: 0, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: "Listeye dön" }));
    await screen.findByText(messages.Game.emptyModule);
    load.mockResolvedValueOnce({ kind: "community", items: [], totalElements: 21, page: 1, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: "Sonraki" }));
    await waitFor(() => expect(load).toHaveBeenLastCalledWith({ kind: "module", gameId, type: "GUIDES", page: 1 }, expect.any(AbortSignal)));
  });
  it.each([401, 404, 429, 500, 503])("%s hatasını boş içerikten ayırır ve yeniden denemeyi sağlar", async (status) => {
    load.mockRejectedValueOnce(new ApiHttpError(status));
    mount();
    expect(await screen.findByRole("alert")).toHaveTextContent(messages.Game.errors[String(status) as keyof typeof messages.Game.errors]);
    expect(screen.queryByText(messages.Game.emptyModule)).toBeNull();
    load.mockResolvedValueOnce({ kind: "achievements", items: [], totalElements: 0, page: 0, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: "Tekrar dene" }));
    await screen.findByText(messages.Game.emptyModule);
  });
  it("yeniden odaklanınca eski kişisel içeriği kaldırıp güncel görünürlüğü okur", async () => {
    load.mockResolvedValueOnce({ kind: "achievements", items: [{ id: contentId, title: "Eski içerik", description: null }], totalElements: 1, page: 0, size: 20 });
    mount();
    await screen.findByText("Eski içerik");
    load.mockReturnValueOnce(new Promise(() => {}));
    fireEvent.focus(window);
    await waitFor(() => expect(screen.queryByText("Eski içerik")).toBeNull());
    expect(screen.getByRole("status")).toHaveTextContent(messages.Game.loading);
  });
  it("oyuncu deneyimleri sekmesinde performans paylaşımlarını da gösterir", async () => {
    load.mockResolvedValue({ kind: "achievements", items: [], totalElements: 0, page: 0, size: 20 });
    mount();
    await screen.findByText(messages.Game.emptyModule);
    expect(screen.queryByText(`performans:${gameId}`)).toBeNull();
    load.mockResolvedValue({ kind: "community", items: [], totalElements: 0, page: 0, size: 20 });
    fireEvent.click(screen.getByRole("button", { name: "Oyuncu deneyimleri" }));
    expect(await screen.findByText(`performans:${gameId}`)).toBeInTheDocument();
    expect(screen.queryByText(messages.Game.emptyModule)).toBeNull();
    expect(screen.queryByText(/^0 /)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Rehberler" }));
    await waitFor(() => expect(screen.queryByText(`performans:${gameId}`)).toBeNull());
  });
});
