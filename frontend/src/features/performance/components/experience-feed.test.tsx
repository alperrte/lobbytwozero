import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getProfileCards } from "@/features/user/services/profile-api";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ExperienceFeed } from "./experience-feed";

const { experiences, searchGames } = vi.hoisted(() => ({ experiences: vi.fn(), searchGames: vi.fn() }));
vi.mock("../services/performance-api", () => ({ performanceApi: { experiences, searchGames } }));
vi.mock("@/features/user/services/profile-api", () => ({ getProfileCards: vi.fn() }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: string | { pathname: string; params?: Record<string, string> }; children: React.ReactNode }) => {
    const target = typeof href === "string" ? href : Object.entries(href.params ?? {}).reduce((path, [key, value]) => path.replace(`[${key}]`, value), href.pathname);
    return <a href={target} {...rest}>{children}</a>;
  }
}));
const cards = vi.mocked(getProfileCards);
const ADA = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e01";
const GONE = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e02";
const item = (id: string, authorId: string, mine = false) => ({
  id, authorId, gameId: "g1", gameTitle: "Test Oyunu", hardware: { cpuName: "Ryzen 5 5600", gpuName: "RTX 3060", ramGb: 16 },
  resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 75, note: "Akıcı", publishedAt: "2026-11-30T10:00:00Z", mine
});
const page = (items: ReturnType<typeof item>[]) => ({ page: 0, size: 12, hasNext: false, totalElements: items.length, items });
const onShare = vi.fn();
const setup = () => render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="UTC"><ExperienceFeed accountId="a1" revision={0} onShare={onShare} /></NextIntlClientProvider>);

describe("Performans akışı", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    experiences.mockResolvedValue(page([item("e1", ADA), item("e2", ADA), item("e3", GONE)]));
    cards.mockResolvedValue([{ userId: ADA, displayName: "Ada Oyuncu", username: "ada", avatar: null }]);
  });
  afterEach(() => vi.useRealTimers());

  it("her kartın üstünde yazarı ve yayın tarihini gösterir; tüm sayfa için tek toplu istek atar", async () => {
    setup();
    const list = await screen.findAllByTestId("experience-card");
    expect(list).toHaveLength(3);
    expect(await screen.findAllByText("Ada Oyuncu")).toHaveLength(2);
    expect(within(list[0]).getByRole("link", { name: /Ada Oyuncu/ })).toHaveAttribute("href", `/players/${ADA}`);
    expect(within(list[0]).getByText("30 Kas 2026")).toBeInTheDocument();
    expect(within(list[0]).getByText("75")).toBeInTheDocument();
    expect(within(list[0]).getByText("1920x1080")).toBeInTheDocument();
    expect(within(list[0]).getByText("Oyuncu beyanı")).toBeInTheDocument();
    // Çözülemeyen yazar nötr etiketle görünür; kimlik veya profil bağlantısı verilmez.
    expect(within(list[2]).getByText(tr.Hardware.author.unavailable)).toBeInTheDocument();
    expect(within(list[2]).queryByRole("link")).toBeNull();
    expect(cards).toHaveBeenCalledTimes(1);
    expect(cards.mock.calls[0][0]).toEqual([ADA, GONE].sort());
  });

  it("Bilgisayarım filtresi, benzerlik rozeti ve donanım kimliği yoktur; akış hardwareProfileId göndermez", async () => {
    setup();
    await screen.findAllByTestId("experience-card");
    expect(screen.queryByRole("combobox", { name: "Bilgisayarım" })).toBeNull();
    expect(screen.queryByText("Aynı ekran kartı")).toBeNull();
    expect(experiences).toHaveBeenCalledWith({ gameId: undefined, resolution: undefined, graphicsPreset: undefined, page: 0 }, expect.any(AbortSignal));
    expect(Object.keys(experiences.mock.calls[0][0])).not.toContain("hardwareProfileId");
  });

  it("araç çubuğu: Filtreler paneli açılıp kapanır, değerler korunur, Deneyim paylaş eylemi çağrılır", async () => {
    setup();
    await screen.findAllByTestId("experience-card");
    const toggle = screen.getByRole("button", { name: "Filtreler" });
    const panel = document.getElementById("performance-filter-panel")!;
    expect(panel).toHaveAttribute("data-state", "closed");
    fireEvent.click(toggle);
    expect(panel).toHaveAttribute("data-state", "open");
    fireEvent.click(screen.getByRole("combobox", { name: "Çözünürlük" }));
    fireEvent.click(await screen.findByRole("option", { name: "2560x1440" }));
    await waitFor(() => expect(experiences).toHaveBeenLastCalledWith(expect.objectContaining({ resolution: "2560x1440", page: 0 }), expect.any(AbortSignal)));
    expect(toggle).toHaveTextContent("1");
    fireEvent.click(toggle);
    expect(panel).toHaveAttribute("data-state", "closed");
    fireEvent.click(toggle);
    expect(screen.getByRole("combobox", { name: "Çözünürlük" })).toHaveTextContent("2560x1440");
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri temizle" }));
    await waitFor(() => expect(experiences).toHaveBeenLastCalledWith(expect.objectContaining({ resolution: undefined }), expect.any(AbortSignal)));
    fireEvent.click(screen.getByRole("button", { name: "Deneyim paylaş" }));
    expect(onShare).toHaveBeenCalledTimes(1);
  });

  it("açık filtre panelinde Escape paneli kapatır ve odağı Filtreler düğmesine verir; görünür sonuç sayısı yoktur", async () => {
    setup();
    await screen.findAllByTestId("experience-card");
    const toggle = screen.getByRole("button", { name: "Filtreler" });
    fireEvent.click(toggle);
    const panel = document.getElementById("performance-filter-panel")!;
    fireEvent.keyDown(screen.getByRole("combobox", { name: "Grafik ayarı" }), { key: "Escape" });
    expect(panel).toHaveAttribute("data-state", "closed");
    expect(toggle).toHaveFocus();
    const status = screen.getByRole("status", { name: "" });
    expect(status).toHaveClass("sr-only");
    expect(status).toHaveTextContent("3 deneyim");
  });

  it("oyun araması: sonuçlar altta açılır, ok tuşlarıyla gezilir, Escape yalnız listeyi kapatır; seçili oyun temizlenebilir", async () => {
    searchGames.mockResolvedValue([{ gameId: "g1", title: "Test Oyunu" }, { gameId: "g2", title: "Başka Oyun" }]);
    setup();
    await screen.findAllByTestId("experience-card");
    const toggle = screen.getByRole("button", { name: "Filtreler" });
    fireEvent.click(toggle);
    const search = screen.getByRole("searchbox", { name: "Oyun" });
    fireEvent.focus(search);
    fireEvent.change(search, { target: { value: "oy" } });
    const first = await screen.findByRole("button", { name: "Test Oyunu" }, { timeout: 2000 });
    const group = screen.getByRole("group", { name: "Oyun sonuçları" });
    expect(group).toContainElement(first);
    search.focus();
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(first).toHaveFocus();
    fireEvent.keyDown(first, { key: "ArrowDown" });
    expect(screen.getByRole("button", { name: "Başka Oyun" })).toHaveFocus();
    fireEvent.keyDown(screen.getByRole("button", { name: "Başka Oyun" }), { key: "ArrowUp" });
    expect(first).toHaveFocus();
    fireEvent.keyDown(first, { key: "ArrowUp" });
    expect(search).toHaveFocus();
    fireEvent.keyDown(search, { key: "Escape" });
    expect(screen.queryByRole("group", { name: "Oyun sonuçları" })).toBeNull();
    expect(document.getElementById("performance-filter-panel")).toHaveAttribute("data-state", "open");
    expect(search).toHaveFocus();
    // Regresyon: seçenekteyken Escape listeyi kapatır; odak alana dönerken liste yeniden açılmaz.
    fireEvent.change(search, { target: { value: "oyun" } });
    fireEvent.keyDown(search, { key: "ArrowDown" });
    const option = await screen.findByRole("button", { name: "Test Oyunu" }, { timeout: 2000 });
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(option).toHaveFocus();
    fireEvent.keyDown(option, { key: "Escape" });
    expect(search).toHaveFocus();
    expect(screen.queryByRole("group", { name: "Oyun sonuçları" })).toBeNull();
    // Yeniden yazınca liste tekrar açılır; seçim oyun filtresini uygular.
    fireEvent.change(search, { target: { value: "oyu" } });
    fireEvent.click(await screen.findByRole("button", { name: "Test Oyunu" }));
    expect(screen.getByTestId("selected-game")).toHaveTextContent("Test Oyunu");
    await waitFor(() => expect(experiences).toHaveBeenLastCalledWith(expect.objectContaining({ gameId: "g1" }), expect.any(AbortSignal)));
    fireEvent.click(screen.getByRole("button", { name: "Oyunu kaldır" }));
    await waitFor(() => expect(experiences).toHaveBeenLastCalledWith(expect.objectContaining({ gameId: undefined }), expect.any(AbortSignal)));
    expect(screen.queryByTestId("selected-game")).toBeNull();
  });

  it("klavye: Enter ile seçimden sonra odak Oyunu kaldır düğmesine, kaldırınca arama alanına geçer; Tab engellenmez", async () => {
    searchGames.mockResolvedValue([{ gameId: "g1", title: "Test Oyunu" }]);
    setup();
    await screen.findAllByTestId("experience-card");
    fireEvent.click(screen.getByRole("button", { name: "Filtreler" }));
    const search = screen.getByRole("searchbox", { name: "Oyun" });
    search.focus();
    fireEvent.change(search, { target: { value: "test" } });
    const option = await screen.findByRole("button", { name: "Test Oyunu" }, { timeout: 2000 });
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(option).toHaveFocus();
    // Tab varsayılanı engellenmez: odak tarayıcının doğal sırasıyla listeden çıkabilir.
    expect(fireEvent.keyDown(option, { key: "Tab" })).toBe(true);
    // Tarayıcıda odaktaki düğmede Enter click üretir; jsdom bunu yapmadığı için click ile temsil edilir.
    expect(fireEvent.keyDown(option, { key: "Enter" })).toBe(true);
    fireEvent.click(option);
    expect(screen.getByTestId("selected-game")).toHaveTextContent("Test Oyunu");
    const clear = screen.getByRole("button", { name: "Oyunu kaldır" });
    expect(clear).toHaveFocus();
    expect(clear).not.toHaveAttribute("tabindex");
    expect(fireEvent.keyDown(clear, { key: "Tab" })).toBe(true);
    fireEvent.keyDown(clear, { key: "Enter" });
    fireEvent.click(clear);
    expect(screen.queryByTestId("selected-game")).toBeNull();
    expect(screen.getByRole("searchbox", { name: "Oyun" })).toHaveFocus();
    // Kaldırma sonrası liste kendiliğinden açılmaz.
    expect(screen.queryByRole("group", { name: "Oyun sonuçları" })).toBeNull();
  });

  it("eski yanıt: authorId alanı olmayan veya null olan kartlar nötr yazar etiketiyle çizilir, liste çökmez", async () => {
    const legacy: Partial<ReturnType<typeof item>> = item("e1", ADA);
    delete legacy.authorId;
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 3, items: [legacy, { ...item("e2", ADA), authorId: null }, item("e3", ADA)] });
    setup();
    const list = await screen.findAllByTestId("experience-card");
    expect(list).toHaveLength(3);
    expect(await within(list[0]).findByText(tr.Hardware.author.unavailable)).toBeInTheDocument();
    expect(within(list[1]).getByText(tr.Hardware.author.unavailable)).toBeInTheDocument();
    expect(within(list[0]).queryByRole("link")).toBeNull();
    expect(await within(list[2]).findByText("Ada Oyuncu")).toBeInTheDocument();
    expect(cards).toHaveBeenCalledTimes(1);
    expect(cards.mock.calls[0][0]).toEqual([ADA]);
  });

  it("boş ve filtreli boş durumları dürüst gösterir", async () => {
    experiences.mockResolvedValue(page([]));
    setup();
    expect(await screen.findByText(tr.Performance.experiences.emptyTitle)).toBeInTheDocument();
    expect(cards).not.toHaveBeenCalled();
  });
});
