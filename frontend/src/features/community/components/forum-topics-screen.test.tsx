import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { resetFollowRecords } from "../hooks/use-forum-follow";
import * as api from "../services/community-api";
import { invalidateListSnapshots } from "../services/list-snapshot";
import type { Forum, PostView } from "../types/community.types";
import { ForumTopicsScreen, topicTitle } from "./forum-topics-screen";

const session = vi.hoisted(() => ({ value: { status: "guest" } as Record<string, unknown> }));
const push = vi.hoisted(() => vi.fn());

vi.mock("@/features/auth", () => ({ useSession: () => session.value }));
vi.mock("next/navigation", () => ({ usePathname: () => "/community/forums/x" }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push, replace: vi.fn() }),
  usePathname: () => "/community/forums/[forumId]",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/community-api", () => ({
  fetchForum: vi.fn(),
  fetchPostPage: vi.fn(),
  followForum: vi.fn(),
  unfollowForum: vi.fn(),
  imageSrc: () => "/img",
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const FORUM_ID = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e11";
const GAME_ID = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e11";
const ME = { status: "authenticated", me: { accountId: "0198a3c2-1111-7d44-9a55-3f1c2b4d5e11", roles: ["PLAYER"] } };
const forum: Forum = {
  id: FORUM_ID,
  gameId: GAME_ID,
  slug: "hades-forumu",
  title: "Hades Forumu",
  description: "Hades üzerine konular.",
  status: "VISIBLE",
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
  followerCount: 3,
  followedByMe: false
};

function topic(overrides: Partial<PostView>): PostView {
  return {
    id: "0198a3c2-eeee-7d44-9a55-3f1c2b4d5e12",
    authorId: "0198a3c2-ffff-7d44-9a55-3f1c2b4d5e13",
    gameId: GAME_ID,
    forumId: FORUM_ID,
    category: "GENERAL",
    body: "Gövde ilk satırı\nikinci satır",
    status: "VISIBLE",
    createdAt: "2026-11-02T10:00:00Z",
    updatedAt: "2026-11-02T10:00:00Z",
    likeCount: 4,
    commentCount: 3,
    likedByMe: false,
    images: [],
    repostOf: null,
    contentType: null,
    title: "Başlıklı konu",
    lastActivityAt: "2026-11-05T12:00:00Z",
    forum: { id: FORUM_ID, slug: "hades-forumu", title: "Hades Forumu", gameId: GAME_ID },
    ...overrides
  };
}

function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ForumTopicsScreen forumId={FORUM_ID} />
    </NextIntlClientProvider>
  );
}

const followLabel = "Hades Forumu forumunu takip et";
const unfollowLabel = "Hades Forumu forumunu takip ediyorsun; takibi bırak";

beforeEach(() => {
  vi.clearAllMocks();
  resetFollowRecords();
  invalidateListSnapshots();
  session.value = { status: "guest" };
  vi.mocked(api.fetchForum).mockResolvedValue(forum);
  vi.mocked(api.fetchAuthorCards).mockResolvedValue([]);
  vi.mocked(api.fetchGameCards).mockResolvedValue([{ gameId: GAME_ID, title: "Hades", coverUrl: "https://cdn.example.test/hades.jpg" }]);
  vi.mocked(api.fetchPostPage).mockResolvedValue({ items: [topic({})], nextCursor: null });
});

describe("Oyun forumu sayfası", () => {
  it("başlıkta oyun adı ve kapağı, forum başlığı ve açıklaması, takipçi sayısı, takip ve yeni konu düğmeleri bulunur", async () => {
    mount();
    const heading = await screen.findByRole("heading", { level: 1, name: "Hades Forumu" });
    expect(screen.getByText("Hades üzerine konular.")).toBeInTheDocument();
    expect(screen.getByText("3 takipçi")).toBeInTheDocument();
    expect(await screen.findByRole("link", { name: "Hades" })).toHaveAttribute("href", expect.stringContaining("/games/[gameId]"));
    const header = heading.closest("header") as HTMLElement;
    expect(header.querySelector("img")).toHaveAttribute("src", "https://cdn.example.test/hades.jpg");
    expect(within(header).getByRole("button", { name: followLabel })).toHaveTextContent("Takip et");
    expect(within(header).getByRole("link", { name: "Konu aç" }).getAttribute("href")).toContain("/community/forums/[forumId]/new");
  });

  it("konular akıştakiyle aynı gönderi kartlarıdır: başlık detaya gider, forum etiketi ve sayaçlar görünür (tablo yok)", async () => {
    mount();
    const title = await screen.findByRole("link", { name: "Başlıklı konu" });
    expect(title.getAttribute("href")).toContain("/community/posts/[postId]");
    const card = title.closest("article") as HTMLElement;
    expect(card).not.toBeNull();
    expect(within(card).getByText(/Gövde ilk satırı/)).toBeInTheDocument();
    expect(within(card).getByRole("link", { name: "Hades Forumu" }).getAttribute("href")).toContain("/community/forums/[forumId]");
    expect(within(card).getByRole("button", { name: /Yorumları göster/ })).toHaveTextContent("3");
    expect(document.querySelector("table")).toBeNull();
    expect(api.fetchPostPage).toHaveBeenCalledWith(expect.stringContaining(`forumId=${FORUM_ID}`), expect.anything());
  });

  it("misafir takip düğmesine basınca girişe yönlenir; istek atılmaz", async () => {
    mount();
    fireEvent.click(await screen.findByRole("button", { name: followLabel }));
    expect(push).toHaveBeenCalledWith({ pathname: "/login", query: { next: "/community/forums/x" } });
    expect(api.followForum).not.toHaveBeenCalled();
  });

  it("oturumlu kullanıcı takip eder ve bırakır; durum ve takipçi sayısı sunucu yanıtıyla güncellenir", async () => {
    session.value = ME;
    vi.mocked(api.followForum).mockResolvedValue({ forumId: FORUM_ID, following: true, followerCount: 4 });
    vi.mocked(api.unfollowForum).mockResolvedValue({ forumId: FORUM_ID, following: false, followerCount: 3 });
    mount();

    fireEvent.click(await screen.findByRole("button", { name: followLabel }));
    const following = await screen.findByRole("button", { name: unfollowLabel });
    expect(following).toHaveAttribute("aria-pressed", "true");
    expect(following).toHaveTextContent("Takip ediliyor");
    expect(screen.getByText("4 takipçi")).toBeInTheDocument();
    expect(api.followForum).toHaveBeenCalledWith(FORUM_ID);

    fireEvent.click(following);
    await waitFor(() => expect(screen.getByText("3 takipçi")).toBeInTheDocument());
    expect(api.unfollowForum).toHaveBeenCalledWith(FORUM_ID);
    expect(screen.getByRole("button", { name: followLabel })).toHaveAttribute("aria-pressed", "false");
  });

  it("takip başarısız olursa durum değişmez ve hata gösterilir", async () => {
    session.value = ME;
    vi.mocked(api.followForum).mockRejectedValue(new ApiHttpError(503));
    mount();
    fireEvent.click(await screen.findByRole("button", { name: followLabel }));
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.getByText("3 takipçi")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: followLabel })).toHaveAttribute("aria-pressed", "false");
  });

  it("forum bulunamazsa dürüst boş durum ve akışa dönüş gösterilir", async () => {
    vi.mocked(api.fetchForum).mockRejectedValue(new ApiHttpError(404));
    mount();
    expect(await screen.findByText("Forum bulunamadı")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Akışa dön" })).toHaveAttribute("href", "/community");
  });

  it("topicTitle uzun ilk satırı kısaltır", () => {
    expect(topicTitle("a".repeat(100), 10)).toBe(`${"a".repeat(9)}…`);
  });
});
