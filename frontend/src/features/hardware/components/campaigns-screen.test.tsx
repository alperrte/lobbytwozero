import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { hardwareApi } from "../services/hardware-api";
import type { DealPost } from "../types/hardware";
import { CampaignsScreen } from "./campaigns-screen";

let query = "";
const push = vi.fn();
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(query) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: React.ReactNode }) => <a href={typeof href === "string" ? href : "/detay"} {...rest}>{children}</a>,
  useRouter: () => ({ push })
}));
vi.mock("../services/hardware-api", () => ({
  dealImageUrl: () => undefined,
  hardwareApi: { dealPosts: vi.fn(), deleteDealPost: vi.fn(), voteDealPost: vi.fn(), unvoteDealPost: vi.fn(), reportDealPost: vi.fn() }
}));

const api = vi.mocked(hardwareApi);
const post: DealPost = {
  id: "d1", category: "GAMES", title: "Oyun indirimi", body: "Büyük oyun indirimi başladı.", sourceName: null, sourceUrl: "https://www.shop.example/deal",
  oldPrice: 200, newPrice: 150, currency: "TRY", endsAt: "2030-01-01T10:00:00Z", expired: false, status: "ACTIVE", upvoteCount: 3, downvoteCount: 1, commentCount: 0,
  viewerVoted: false, viewerVote: null, mine: false, version: 1, createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-01T10:00:00Z", image: null
};
const show = () => render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="UTC"><CampaignsScreen /></NextIntlClientProvider>);

beforeEach(() => {
  vi.clearAllMocks();
  query = "";
  api.dealPosts.mockResolvedValue({ items: [post], page: 0, size: 20, totalElements: 7, totalPages: 1 });
});

describe("Kampanyalar ekranı", () => {
  it("görünür başlık ve sonuç sayısı yoktur; paylaş bağlantısı araç çubuğundadır, sayı yalnız ekran okuyucuya duyurulur", async () => {
    show();
    await screen.findByRole("link", { name: "Oyun indirimi" });
    const heading = screen.getByRole("heading", { level: 1, name: tr.Hardware.campaigns.title });
    expect(heading).toHaveClass("sr-only");
    expect(screen.getByRole("link", { name: tr.Hardware.deals.create })).toHaveAttribute("href", "/hardware/campaigns/new");
    const status = screen.getByRole("status");
    expect(status).toHaveClass("sr-only");
    expect(status).toHaveTextContent("7");
    expect(screen.getByRole("link", { name: /^shop\.example sitesine git\s*\(yeni sekmede açılır\)$/ })).toHaveAttribute("target", "_blank");
  });
  it("kategori ve sıralama yalnız Filtreler açılınca erişilebilir olur; etkin filtre sayısı düğmede görünür", async () => {
    query = "category=GAMES&sort=POPULAR";
    show();
    await screen.findByRole("link", { name: "Oyun indirimi" });
    const toggle = screen.getByRole("button", { name: new RegExp(tr.Hardware.catalog.filters) });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(toggle).toHaveTextContent("2");
    const panel = document.getElementById("deal-filter-panel")!;
    expect(panel).toHaveAttribute("inert");
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(panel).not.toHaveAttribute("inert");
    expect(within(panel).getByText(tr.Hardware.deals.categoryFilter)).toBeInTheDocument();
    expect(within(panel).getByText(tr.Hardware.deals.sortLabel)).toBeInTheDocument();
    fireEvent.click(within(panel).getByRole("button", { name: tr.Hardware.deals.clearFilters }));
    await waitFor(() => expect(push).toHaveBeenCalledWith({ pathname: "/hardware/campaigns", query: {} }, { scroll: false }));
  });
});
