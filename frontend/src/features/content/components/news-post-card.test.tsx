import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import type { ContentCard } from "../types/content.types";
import type { CardContext } from "./content-card";
import { NewsPostCard } from "./news-post-card";

const ME = "11111111-1111-4111-8111-111111111111";
const OTHER = "22222222-2222-4222-8222-222222222222";
const ID = "33333333-3333-4333-8333-333333333333";
const push = vi.fn();

const href = (value: unknown) => (typeof value === "string" ? value : JSON.stringify(value));
vi.mock("next/navigation", () => ({ usePathname: () => "/tr/topluluk/haberler", useSearchParams: () => new URLSearchParams() }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push, replace: vi.fn() }),
  Link: ({ href: target, children, ...rest }: { href: unknown; children: ReactNode }) => createElement("a", { href: href(target), ...rest }, children)
}));
vi.mock("../services/content-api", () => ({
  deleteContent: vi.fn(), voteContent: vi.fn(), clearContentVote: vi.fn(),
  fetchComments: vi.fn().mockResolvedValue({ items: [], nextCursor: null, commentCount: 3 }),
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  reportContent: vi.fn()
}));

const context: CardContext = {
  author: () => ({ state: "found", value: { userId: OTHER, displayName: "Ada", username: null, avatarUrl: null } }) as ReturnType<CardContext["author"]>,
  game: () => ({ state: "missing" }),
  categoryName: (code) => ({ PC: "PC", RPG: "Rol yapma", PATCH: "Yama", CAMPAIGN: "Kampanya" })[code] ?? null
};

function card(patch: Partial<ContentCard> = {}): ContentCard {
  return {
    id: ID,
    authorId: ME,
    type: "NEWS",
    locale: "tr",
    title: "Yeni sezon başlıyor",
    summary: "Kısa özet",
    gameId: null,
    categories: ["PC", "RPG", "PATCH", "CAMPAIGN"],
    coverSrc: null,
    coverAlt: null,
    featured: false,
    publishedAt: "2026-12-19T09:00:00Z",
    eventId: null,
    campaign: null,
    interaction: { upvoteCount: 5, downvoteCount: 1, score: 4, commentCount: 3, myVote: null },
    ...patch
  };
}

const guest: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
const owner: Viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
const onRemoved = vi.fn();

function mount(item: ContentCard, viewer: Viewer) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <NewsPostCard card={item} context={context} viewer={viewer} onChange={vi.fn()} onRemoved={onRemoved} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => vi.clearAllMocks());

describe("NewsPostCard (Topluluk gönderi kartıyla aynı düzen)", () => {
  it("başlık detaya bağlanır; skor ve yorum sayısı görünür; kampanya kategorisi etiket olarak tekrar edilmez", () => {
    mount(card(), guest);
    expect(screen.getByRole("link", { name: "Yeni sezon başlıyor" })).toHaveAttribute(
      "href",
      href({ pathname: "/community/news/[contentId]", params: { contentId: ID } })
    );
    expect(screen.getByRole("group", { name: "Haber oyu: 5 yukarı oy, 1 aşağı oy" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "3 yorum, yorumları aç" })).toHaveAttribute("aria-expanded", "false");
    const article = screen.getByRole("article");
    expect(article).toHaveTextContent("Rol yapma");
    expect(within(article).queryByText("Kampanya")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "İçerik işlemleri" })).not.toBeInTheDocument();
  });

  it("yorum simgesi kart altında yorumları açıp kapatır", async () => {
    mount(card(), guest);
    const toggle = screen.getByRole("button", { name: "3 yorum, yorumları aç" });
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(await screen.findByRole("heading", { name: "Yorumlar" })).toBeInTheDocument();
    fireEvent.click(toggle);
    expect(screen.queryByRole("heading", { name: "Yorumlar" })).not.toBeInTheDocument();
  });

  it("resmî duyuru rozetle ayrılır (sabitleme yok)", () => {
    mount(card({ type: "ANNOUNCEMENT", authorId: OTHER }), guest);
    expect(screen.getByText("Resmî duyuru")).toBeInTheDocument();
  });

  it("misafir oy verince giriş sayfasına yönlendirilir", () => {
    mount(card(), guest);
    fireEvent.click(screen.getByRole("button", { name: /Yukarı oy ver/ }));
    expect(push).toHaveBeenCalledWith({ pathname: "/login", query: { next: "/tr/topluluk/haberler" } });
    expect(api.voteContent).not.toHaveBeenCalled();
  });

  it("sahibi düzenler ve onaydan sonra siler; başkası yalnız raporlayabilir", async () => {
    vi.mocked(api.deleteContent).mockResolvedValue(undefined);
    const view = mount(card(), owner);
    fireEvent.click(screen.getByRole("button", { name: "İçerik işlemleri" }));
    // Kişi kendi haberini raporlayamaz.
    expect(screen.queryByRole("menuitem", { name: "Raporla" })).not.toBeInTheDocument();
    expect(screen.getByRole("menuitem", { name: "Düzenle" })).toHaveAttribute(
      "href",
      href({ pathname: "/community/news/edit/[contentId]", params: { contentId: ID } })
    );
    fireEvent.click(screen.getByRole("menuitem", { name: "Sil" }));
    fireEvent.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Kalıcı olarak sil" }));
    await waitFor(() => expect(onRemoved).toHaveBeenCalledWith(ID));
    expect(api.deleteContent).toHaveBeenCalledWith(ID);
    view.unmount();

    // Giriş yapmış başka kullanıcı: menüde yalnız "Raporla" vardır; düzenleme ve silme yoktur.
    mount(card({ authorId: OTHER }), owner);
    fireEvent.click(screen.getByRole("button", { name: "İçerik işlemleri" }));
    expect(screen.getByRole("menuitem", { name: "Raporla" })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Düzenle" })).not.toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Sil" })).not.toBeInTheDocument();
  });
});
