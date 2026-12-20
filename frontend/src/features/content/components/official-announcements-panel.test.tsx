import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import { OfficialAnnouncementsPanel } from "./official-announcements-panel";

let viewer: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("../hooks/use-paged-list", () => ({
  usePagedList: () => ({ items: [], loading: false, error: null, hasMore: false, loadingMore: false,
    moreError: null, reload: vi.fn(), loadMore: vi.fn() })
}));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: string; children: ReactNode }) => createElement("a", { href, ...rest }, children)
}));

function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <OfficialAnnouncementsPanel />
    </NextIntlClientProvider>
  );
}

describe("OfficialAnnouncementsPanel", () => {
  it("duyuru oluşturma bağlantısını yalnız ADMIN için gösterir", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    const screenView = mount();
    expect(screen.queryByRole("link", { name: "Resmî duyuru oluştur" })).not.toBeInTheDocument();
    screenView.unmount();
    viewer = { status: "authenticated", accountId: "22222222-2222-4222-8222-222222222222", isAdmin: true, canModerate: true };
    mount();
    expect(screen.getByRole("link", { name: "Resmî duyuru oluştur" })).toHaveAttribute("href", "/community/news/announcements/new");
  });
});
