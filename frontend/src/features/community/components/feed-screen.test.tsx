import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { resetFollowRecords } from "../hooks/use-forum-follow";
import * as api from "../services/community-api";
import { invalidateListSnapshots } from "../services/list-snapshot";
import type { Forum, PostView } from "../types/community.types";
import { FeedScreen } from "./feed-screen";

const session = vi.hoisted(() => ({ value: { status: "guest" } as Record<string, unknown> }));
const search = vi.hoisted(() => ({ value: "" }));
const replace = vi.hoisted(() => vi.fn());

vi.mock("@/features/auth", () => ({ useSession: () => session.value }));
vi.mock("next/navigation", () => ({
  useSearchParams: () => new URLSearchParams(search.value),
  usePathname: () => "/community"
}));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace }),
  usePathname: () => "/community",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/community-api", () => ({
  fetchPostPage: vi.fn(),
  fetchForums: vi.fn(),
  searchGames: vi.fn().mockResolvedValue([]),
  followForum: vi.fn(),
  unfollowForum: vi.fn(),
  imageSrc: () => "/img",
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const ME = { status: "authenticated", me: { accountId: "0198a3c2-1111-7d44-9a55-3f1c2b4d5e11", roles: ["PLAYER"] } };
const FORUM_ID = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e11";
const GAME_ID = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e11";

function post(id: string, overrides: Partial<PostView>): PostView {
  return {
    id,
    authorId: "0198a3c2-ffff-7d44-9a55-3f1c2b4d5e13",
    gameId: null,
    forumId: null,
    category: "GENERAL",
    body: "Metin",
    status: "VISIBLE",
    createdAt: "2026-12-18T10:00:00Z",
    updatedAt: "2026-12-18T10:00:00Z",
    likeCount: 0,
    commentCount: 0,
    likedByMe: false,
    images: [],
    repostOf: null,
    contentType: null,
    title: null,
    forum: null,
    ...overrides
  };
}

const general = post("0198a3c2-0001-7d44-9a55-3f1c2b4d5e12", { body: "Genel gönderi" });
const topic = post("0198a3c2-0002-7d44-9a55-3f1c2b4d5e12", {
  body: "Konu metni",
  title: "Hades boss rehberi",
  gameId: GAME_ID,
  forumId: FORUM_ID,
  forum: { id: FORUM_ID, slug: "hades-forumu", title: "Hades Forumu", gameId: GAME_ID }
});
const otherForum: Forum = {
  id: "0198a3c2-cccc-7d44-9a55-3f1c2b4d5e11",
  gameId: null,
  slug: "celeste",
  title: "Celeste Forumu",
  description: null,
  status: "VISIBLE",
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
  followerCount: 0,
  followedByMe: false
};

function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <FeedScreen />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  resetFollowRecords();
  invalidateListSnapshots();
  session.value = { status: "guest" };
  search.value = "";
  vi.mocked(api.fetchPostPage).mockResolvedValue({ items: [topic, general], nextCursor: null });
  vi.mocked(api.fetchForums).mockResolvedValue({ items: [otherForum], nextCursor: null });
  vi.mocked(api.fetchAuthorCards).mockResolvedValue([]);
  vi.mocked(api.fetchGameCards).mockResolvedValue([]);
});

describe("Topluluk akışı", () => {
  it("genel gönderiler ve forum konuları tek listede karışık gelir; forum konusunda forum adı forum sayfasına bağlantıdır", async () => {
    mount();
    const title = await screen.findByRole("link", { name: "Hades boss rehberi" });
    const items = screen.getAllByRole("article");
    expect(items).toHaveLength(2);
    const topicCard = title.closest("article") as HTMLElement;
    expect(within(topicCard).getByRole("link", { name: "Hades Forumu" }).getAttribute("href")).toContain("/community/forums/[forumId]");
    const generalCard = screen.getByText("Genel gönderi").closest("article") as HTMLElement;
    expect(within(generalCard).queryByRole("link", { name: /Forum/ })).toBeNull();
    expect(vi.mocked(api.fetchPostPage).mock.calls[0][0]).not.toContain("scope");
    expect(screen.queryByRole("link", { name: "Oyun Forumları" })).toBeNull();
  });

  it("'Takip ettiklerim' sunucuda süzülür (scope=FOLLOWING) ve boşken yol gösteren mesaj gösterilir", async () => {
    session.value = ME;
    search.value = "scope=following";
    vi.mocked(api.fetchPostPage).mockResolvedValue({ items: [], nextCursor: null });
    mount();
    expect(await screen.findByText("Takip ettiğin forumlarda konu yok")).toBeInTheDocument();
    expect(vi.mocked(api.fetchPostPage).mock.calls[0][0]).toContain("scope=FOLLOWING");
    expect(screen.getByRole("link", { name: "Takip ettiklerim" })).toHaveAttribute("aria-current", "page");
  });

  it("misafirin takip akışı istenmez; giriş çağrısı gösterilir", async () => {
    search.value = "scope=following";
    mount();
    expect(await screen.findByText("Takip ettiğin forumları görmek için giriş yap")).toBeInTheDocument();
    expect(api.fetchPostPage).not.toHaveBeenCalled();
  });

  it("takip akışındayken panelden takip edilen forum akışı yeniden yükler; Tümü'nde akış yeniden istenmez", async () => {
    session.value = ME;
    search.value = "scope=following";
    vi.mocked(api.followForum).mockResolvedValue({ forumId: otherForum.id, following: true, followerCount: 1 });
    mount();
    await screen.findByRole("link", { name: "Hades boss rehberi" });
    const before = vi.mocked(api.fetchPostPage).mock.calls.length;
    const [button] = await screen.findAllByRole("button", { name: "Celeste Forumu forumunu takip et" });
    fireEvent.click(button);
    await waitFor(() => expect(vi.mocked(api.fetchPostPage).mock.calls.length).toBe(before + 1));
  });

  it("gönderi detayından dönünce yüklenmiş akış yeniden istenmez (bellek içi anlık görüntü)", async () => {
    const first = mount();
    await screen.findByRole("link", { name: "Hades boss rehberi" });
    first.unmount();
    expect(api.fetchPostPage).toHaveBeenCalledTimes(1);
    mount();
    expect(screen.getByRole("link", { name: "Hades boss rehberi" })).toBeInTheDocument();
    expect(api.fetchPostPage).toHaveBeenCalledTimes(1);
  });

  it("mobilde 'Oyun Forumları' düğmesi aynı paneli diyalogda açar", async () => {
    mount();
    await screen.findByRole("link", { name: "Hades boss rehberi" });
    fireEvent.click(screen.getByRole("button", { name: /Oyun Forumları/ }));
    const dialog = [...document.querySelectorAll("dialog")].find((element) => element.textContent?.includes("Oyun Forumları")) as HTMLDialogElement;
    expect(within(dialog).getByRole("heading", { name: "Oyun Forumları", hidden: true })).toBeInTheDocument();
    expect(await within(dialog).findByRole("link", { name: "Celeste Forumu", hidden: true })).toBeInTheDocument();
  });
});
