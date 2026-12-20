import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import { ProfileNewsPanel } from "./profile-news-panel";

const ME = "11111111-1111-4111-8111-111111111111";
let viewer: Viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("../hooks/use-card-context", () => ({ useCardContext: () => ({}) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("./news-post-card", () => ({
  NewsPostCard: ({ card, status }: { card: { title: string }; status: string }) => <article>{`${card.title}|${status}`}</article>
}));
vi.mock("../services/content-api", () => ({ fetchManaged: vi.fn() }));

function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <ProfileNewsPanel />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
});

describe("ProfileNewsPanel (profil → Haberler)", () => {
  it("yalnız kendi yayımlanmış haberlerini ister ve listeler; taslak istenmez", async () => {
    vi.mocked(api.fetchManaged).mockResolvedValue({
      items: [{ id: "a", title: "Yama notları", status: "PUBLISHED" }] as never,
      nextCursor: null
    });
    mount();
    expect(await screen.findByText("Yama notları|PUBLISHED")).toBeInTheDocument();
    expect(api.fetchManaged).toHaveBeenCalledTimes(1);
    expect(vi.mocked(api.fetchManaged).mock.calls[0][0]).toEqual({ scope: "OWN", status: "PUBLISHED", type: "", locale: "tr" });
    expect(screen.getByRole("heading", { name: "Haberlerim" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Haber Paylaş" })).toHaveAttribute("href", "/community/news/new");
  });

  it("haber yoksa dürüst boş durum gösterir", async () => {
    vi.mocked(api.fetchManaged).mockResolvedValue({ items: [], nextCursor: null });
    mount();
    expect(await screen.findByText("Henüz yayımlanmış haberin yok")).toBeInTheDocument();
  });

  it("oturum yoksa istek atılmaz", () => {
    viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
    mount();
    expect(api.fetchManaged).not.toHaveBeenCalled();
  });
});
