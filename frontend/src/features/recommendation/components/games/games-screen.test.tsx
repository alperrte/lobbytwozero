import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { RecommendationScopeContext } from "../../hooks/recommendation-scope";
import { enrichmentApi } from "../../services/enrichment-api";
import { recommendationApi } from "../../services/recommendation-api";
import { recommendationCache } from "../../services/recommendation-cache";
import type { RecommendationRun } from "../../types/recommendation";
import type { GameFilterValue } from "./game-filters";
import { GamesScreen } from "./games-screen";

vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: string; children: ReactNode } & Record<string, unknown>) => <a {...rest} href={href}>{children}</a>
}));
vi.mock("../../services/recommendation-api", () => ({ recommendationApi: { listRuns: vi.fn(), getRun: vi.fn(), generateGames: vi.fn() } }));
vi.mock("../../services/enrichment-api", () => ({ enrichmentApi: { hasFavoriteGenres: vi.fn(async () => true) } }));
vi.mock("./game-filters", () => ({
  GameFilters: ({ value, onChange }: { value: GameFilterValue; onChange: (value: GameFilterValue) => void }) =>
    <button type="button" onClick={() => onChange({ ...value, genre: "rpg", platform: "pc", size: 6 })}>filtre-sec</button>
}));
vi.mock("./game-run-view", () => ({
  GameRunView: ({ run, fresh }: { run: RecommendationRun; fresh: boolean }) => <p>liste:{run.runId}:{fresh ? "yeni" : "kayitli"}</p>,
  RunMeta: () => null
}));

const api = vi.mocked(recommendationApi);
const games = tr.Recommendation.games;
const common = tr.Recommendation.common;
const run = (runId: string): RecommendationRun => ({ runId, algorithmVersion: "v", createdAt: "2026-11-20T10:00:00Z", status: "PARTIAL", genre: null, platform: null, items: [], limitations: [] });

function renderScreen() {
  render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
    <RecommendationScopeContext.Provider value={{ accountId: "acc", consentRequired: vi.fn() }}><GamesScreen /></RecommendationScopeContext.Provider>
  </NextIntlClientProvider>);
}

/** Pencereyi açar; açan düğmeye odak verir (gerçek tıklamada odak zaten oradadır). */
function openDialog() {
  const opener = screen.getByRole("button", { name: games.generateTitle });
  opener.focus();
  fireEvent.click(opener);
  return { opener, dialog: screen.getByRole("dialog", { name: games.generateTitle }) };
}

afterEach(() => {
  vi.clearAllMocks();
  recommendationCache.clear();
});

describe("GamesScreen", () => {
  it("açılışta yalnız son çalışmayı okur; POST /games göndermez ve form kartı görünmez", async () => {
    api.listRuns.mockResolvedValue({ items: [{ runId: "r-1", algorithmVersion: "v", createdAt: "t", genre: null, platform: null, resultCount: 3 }], nextCursor: null });
    api.getRun.mockResolvedValue(run("r-1"));
    renderScreen();
    expect(await screen.findByText("liste:r-1:kayitli")).toBeInTheDocument();
    expect(api.listRuns).toHaveBeenCalledWith({ size: 1 }, expect.any(AbortSignal));
    expect(api.generateGames).not.toHaveBeenCalled();
    expect(screen.getByRole("heading", { name: games.latestTitle })).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "filtre-sec" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: games.generateTitle })).toHaveAttribute("aria-haspopup", "dialog");
    expect(screen.getByRole("link", { name: games.openHistory })).toHaveAttribute("href", "/for-you/history");
  });

  it("hiç çalışma yoksa dürüst boş durum gösterir", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    renderScreen();
    expect(await screen.findByText(games.noRunTitle)).toBeInTheDocument();
    expect(api.getRun).not.toHaveBeenCalled();
  });

  it("pencereyi açmak istek göndermez; Escape kapatır ve odak açan düğmeye döner", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { opener, dialog } = openDialog();
    expect(within(dialog).getByRole("button", { name: "filtre-sec" })).toBeInTheDocument();
    expect(api.generateGames).not.toHaveBeenCalled();
    fireEvent(dialog, new Event("cancel", { cancelable: true }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(opener).toHaveFocus();
    expect(api.generateGames).not.toHaveBeenCalled();
  });

  it("'Vazgeç' pencereyi kapatır ve istek atmaz; filtre seçimi yeniden açılışta korunur", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    api.generateGames.mockResolvedValue(run("r-new"));
    renderScreen();
    await screen.findByText(games.noRunTitle);
    let { dialog } = openDialog();
    fireEvent.click(within(dialog).getByRole("button", { name: "filtre-sec" }));
    fireEvent.click(within(dialog).getByRole("button", { name: common.cancel }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(api.generateGames).not.toHaveBeenCalled();
    ({ dialog } = openDialog());
    fireEvent.click(within(dialog).getByRole("button", { name: games.generate }));
    await screen.findByText("liste:r-new:yeni");
    expect(api.generateGames).toHaveBeenCalledWith({ genre: "rpg", platform: "pc", size: 6 });
  });

  it("profil okunamazsa favori türlerin eksik olduğunu varsaymaz", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    vi.mocked(enrichmentApi.hasFavoriteGenres).mockRejectedValueOnce(new ApiHttpError(503));
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { dialog } = openDialog();
    expect(within(dialog).getByRole("button", { name: games.generate })).toBeEnabled();
    expect(screen.queryByText(games.missingFavoriteGenres)).not.toBeInTheDocument();
  });

  it("favori tür yoksa pencerede profil düzenleme ipucu gösterir", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    vi.mocked(enrichmentApi.hasFavoriteGenres).mockResolvedValueOnce(false);
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { dialog } = openDialog();
    expect(await within(dialog).findByText(games.missingFavoriteGenres)).toBeInTheDocument();
    expect(within(dialog).getByRole("link", { name: games.editProfile })).toHaveAttribute("href", "/profile/edit");
  });

  it("'Oluştur' seçili filtrelerle tek POST atar, pencereyi kapatır ve sonuç alanına odaklanır", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    api.generateGames.mockResolvedValue(run("r-new"));
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { dialog } = openDialog();
    fireEvent.click(within(dialog).getByRole("button", { name: "filtre-sec" }));
    const generate = within(dialog).getByRole("button", { name: games.generate });
    fireEvent.click(generate);
    fireEvent.click(generate);
    expect(await screen.findByText("liste:r-new:yeni")).toBeInTheDocument();
    expect(api.generateGames).toHaveBeenCalledTimes(1);
    expect(api.generateGames).toHaveBeenCalledWith({ genre: "rpg", platform: "pc", size: 6 });
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    const heading = screen.getByRole("heading", { name: games.freshTitle });
    expect(heading).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole("region", { name: games.freshTitle })).toHaveFocus());
  });

  it("üretim sürerken gönder ve vazgeç düğmeleri kilitlidir, pencere Escape ile kapanmaz", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    let finish: (value: RecommendationRun) => void = () => undefined;
    api.generateGames.mockReturnValue(new Promise<RecommendationRun>((resolve) => { finish = resolve; }));
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { dialog } = openDialog();
    fireEvent.click(within(dialog).getByRole("button", { name: games.generate }));
    await waitFor(() => expect(within(dialog).getByRole("button", { name: common.working })).toBeDisabled());
    expect(within(dialog).getByRole("button", { name: common.cancel })).toBeDisabled();
    fireEvent(dialog, new Event("cancel", { cancelable: true }));
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    await act(async () => finish(run("r-late")));
    expect(await screen.findByText("liste:r-late:yeni")).toBeInTheDocument();
  });

  it("geçmiş sınırı dolunca pencere açık kalır ve açıklayıcı hata gösterir", async () => {
    api.listRuns.mockResolvedValue({ items: [], nextCursor: null });
    api.generateGames.mockRejectedValue(new ApiHttpError(429, { code: "HISTORY_LIMIT_REACHED" }));
    renderScreen();
    await screen.findByText(games.noRunTitle);
    const { dialog } = openDialog();
    fireEvent.click(within(dialog).getByRole("button", { name: games.generate }));
    expect(await within(dialog).findByRole("alert")).toHaveTextContent(tr.Recommendation.errors.codes.HISTORY_LIMIT_REACHED.title);
    expect(screen.getByRole("dialog")).toBeInTheDocument();
  });

  it("son çalışma okunamazsa bölüm hatası ve tekrar dene sunar", async () => {
    api.listRuns.mockRejectedValueOnce(new ApiHttpError(503)).mockResolvedValueOnce({ items: [], nextCursor: null });
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: tr.Recommendation.common.retry }));
    await waitFor(() => expect(screen.getByText(games.noRunTitle)).toBeInTheDocument());
    expect(api.generateGames).not.toHaveBeenCalled();
  });
});
