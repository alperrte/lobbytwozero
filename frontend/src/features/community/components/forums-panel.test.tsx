import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { resetFollowRecords } from "../hooks/use-forum-follow";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/community-api";
import { invalidateListSnapshots } from "../services/list-snapshot";
import type { Forum } from "../types/community.types";
import { ForumsPanel, SEARCH_DEBOUNCE_MS } from "./forums-panel";

vi.mock("next/navigation", () => ({ usePathname: () => "/community" }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/community-api", () => ({
  fetchForums: vi.fn(),
  searchGames: vi.fn(),
  followForum: vi.fn(),
  unfollowForum: vi.fn(),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const member: Viewer = { status: "authenticated", accountId: "0198a3c2-1111-7d44-9a55-3f1c2b4d5e11", canModerate: false };
const guest: Viewer = { status: "guest", accountId: null, canModerate: false };

function forum(id: string, title: string, gameId: string, overrides: Partial<Forum> = {}): Forum {
  return {
    id,
    gameId,
    slug: title.toLowerCase().replace(/\s+/g, "-"),
    title,
    description: null,
    status: "VISIBLE",
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
    followerCount: 0,
    followedByMe: false,
    ...overrides
  };
}

const hades = forum("0198a3c2-0001-7d44-9a55-3f1c2b4d5e11", "Hades Forumu", "0198a3c2-a001-7d44-9a55-3f1c2b4d5e11", { followedByMe: true, followerCount: 2 });
const celeste = forum("0198a3c2-0002-7d44-9a55-3f1c2b4d5e11", "Celeste Forumu", "0198a3c2-a002-7d44-9a55-3f1c2b4d5e11", { followerCount: 1 });
const stardew = forum("0198a3c2-0003-7d44-9a55-3f1c2b4d5e11", "Çiftlik sohbetleri", "0198a3c2-a003-7d44-9a55-3f1c2b4d5e11");

function mount(viewer: Viewer = member) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ForumsPanel viewer={viewer} />
    </NextIntlClientProvider>
  );
}

function section(name: string) {
  return screen.getByRole("group", { name });
}

beforeEach(() => {
  vi.clearAllMocks();
  resetFollowRecords();
  invalidateListSnapshots();
  vi.mocked(api.fetchForums).mockImplementation(async (options) =>
    options.followed === true ? { items: [hades], nextCursor: null } : { items: [celeste], nextCursor: null }
  );
  vi.mocked(api.fetchGameCards).mockResolvedValue([{ gameId: hades.gameId as string, title: "Hades", coverUrl: null }]);
});

afterEach(() => {
  vi.useRealTimers();
});

describe("Oyun Forumları paneli", () => {
  it("takip ettiğim forumları ve keşfedilecek diğer forumları ayrı bölümlerde, oyun adı ve takipçi sayısıyla listeler", async () => {
    mount();
    expect(await screen.findByRole("link", { name: "Hades Forumu" })).toBeInTheDocument();
    expect(within(section("Takip ettiklerin")).getByRole("link", { name: "Hades Forumu" })).toBeInTheDocument();
    expect(within(section("Keşfet")).getByRole("link", { name: "Celeste Forumu" })).toBeInTheDocument();
    expect(await screen.findByText("Hades · 2 takipçi")).toBeInTheDocument();
    // Dar satırda kısa etiket; kesilen forum adı title ile tam okunur.
    const unfollow = within(section("Takip ettiklerin")).getByRole("button", { name: "Hades Forumu forumunu takip ediyorsun; takibi bırak" });
    expect(unfollow).toHaveTextContent("Takipte");
    expect(within(section("Takip ettiklerin")).getByRole("link", { name: "Hades Forumu" })).toHaveAttribute("title", "Hades Forumu");
    expect(api.fetchForums).toHaveBeenCalledWith(expect.objectContaining({ followed: true }), expect.anything());
    expect(api.fetchForums).toHaveBeenCalledWith(expect.objectContaining({ followed: false }), expect.anything());
  });

  it("misafir için takip bölümü yoktur ve liste takip süzgeci olmadan istenir", async () => {
    mount(guest);
    expect(await screen.findByRole("link", { name: "Celeste Forumu" })).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Takip ettiklerin" })).toBeNull();
    expect(section("Forumlar")).toBeInTheDocument();
    expect(api.fetchForums).toHaveBeenCalledTimes(1);
    expect(vi.mocked(api.fetchForums).mock.calls[0][0]).not.toHaveProperty("followed");
  });

  it("takip edilen forum listeler yeniden istenmeden 'Takip ettiklerin' bölümüne taşınır", async () => {
    vi.mocked(api.followForum).mockResolvedValue({ forumId: celeste.id, following: true, followerCount: 2 });
    mount();
    await screen.findByRole("link", { name: "Celeste Forumu" });
    const calls = vi.mocked(api.fetchForums).mock.calls.length;

    fireEvent.click(screen.getByRole("button", { name: "Celeste Forumu forumunu takip et" }));
    expect(await within(section("Takip ettiklerin")).findByRole("link", { name: "Celeste Forumu" })).toBeInTheDocument();
    expect(within(section("Keşfet")).queryByRole("link", { name: "Celeste Forumu" })).toBeNull();
    expect(within(section("Keşfet")).getByText("Keşfedilecek başka forum yok.")).toBeInTheDocument();
    expect(api.fetchForums).toHaveBeenCalledTimes(calls);
  });

  it("arama yazmayı bırakınca çalışır, önceki aramayı iptal eder ve oyun adıyla bulunan forumları da getirir", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.mocked(api.searchGames).mockResolvedValue([{ gameId: stardew.gameId as string, title: "Stardew Valley", coverUrl: null }]);
    mount();
    await screen.findByRole("link", { name: "Celeste Forumu" });
    vi.mocked(api.fetchForums).mockResolvedValue({ items: [stardew], nextCursor: null });
    const input = screen.getByRole("searchbox", { name: "Forum ya da oyun ara" });

    fireEvent.change(input, { target: { value: "st" } });
    await act(async () => {
      vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 50);
    });
    fireEvent.change(input, { target: { value: "stardew" } });
    expect(api.searchGames).not.toHaveBeenCalled();
    await act(async () => {
      vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    });

    expect(api.searchGames).toHaveBeenCalledTimes(1);
    expect(api.searchGames).toHaveBeenCalledWith("stardew", expect.any(AbortSignal));
    expect(await within(section("Arama sonuçları")).findByRole("link", { name: "Çiftlik sohbetleri" })).toBeInTheDocument();
    expect(api.fetchForums).toHaveBeenLastCalledWith({ q: "stardew", gameIds: [stardew.gameId], limit: 20 }, expect.any(AbortSignal));
  });

  it("yeni sorgu bir önceki uçuştaki isteği iptal eder; eşleşme yoksa dürüst boş mesaj gösterilir", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const signals: AbortSignal[] = [];
    vi.mocked(api.searchGames).mockImplementation((_q, signal) => {
      if (signal) signals.push(signal);
      return Promise.resolve([]);
    });
    mount();
    await screen.findByRole("link", { name: "Celeste Forumu" });
    vi.mocked(api.fetchForums).mockResolvedValue({ items: [], nextCursor: null });
    const input = screen.getByRole("searchbox", { name: "Forum ya da oyun ara" });

    fireEvent.change(input, { target: { value: "abc" } });
    await act(async () => {
      vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    });
    fireEvent.change(input, { target: { value: "abcd" } });
    expect(signals[0]?.aborted).toBe(true);
    await act(async () => {
      vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    });
    expect(await screen.findByText("Bu adla eşleşen forum yok.")).toBeInTheDocument();
  });

  it("oyun kataloğu araması başarısız olursa yalnız forum adında aranır", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.mocked(api.searchGames).mockRejectedValue(new Error("game down"));
    mount();
    await screen.findByRole("link", { name: "Celeste Forumu" });
    vi.mocked(api.fetchForums).mockResolvedValue({ items: [celeste], nextCursor: null });
    fireEvent.change(screen.getByRole("searchbox", { name: "Forum ya da oyun ara" }), { target: { value: "cel" } });
    await act(async () => {
      vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    });
    expect(await within(section("Arama sonuçları")).findByRole("link", { name: "Celeste Forumu" })).toBeInTheDocument();
    expect(api.fetchForums).toHaveBeenLastCalledWith({ q: "cel", gameIds: [], limit: 20 }, expect.any(AbortSignal));
  });
});
