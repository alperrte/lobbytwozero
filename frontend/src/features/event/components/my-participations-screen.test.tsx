import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/event-api";
import { MyParticipationsScreen } from "./my-participations-screen";

const viewer: Viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", canCreate: true, isStaff: false };
let search = "";
const replace = vi.fn();

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(search) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace }),
  usePathname: () => "/events/mine",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/event-api", () => ({
  fetchMyParticipations: vi.fn().mockResolvedValue({ items: [], page: 0, totalItems: 0, hasNext: false }),
  leaveEvent: vi.fn(),
  fetchUserCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

function renderScreen() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <MyParticipationsScreen />
    </NextIntlClientProvider>
  );
}

const filter = () => screen.getByRole("combobox", { name: "Katılım durumu" });

describe("MyParticipationsScreen durum filtresi", () => {
  beforeEach(() => {
    search = "";
    replace.mockClear();
    vi.mocked(api.fetchMyParticipations).mockClear();
  });

  it("sekme yerine tek açılır liste gösterir; varsayılan Tümü'dür ve tüm kayıtlar istenir", async () => {
    renderScreen();
    expect(filter().textContent).toContain("Tümü");
    expect(screen.queryByRole("navigation", { name: "Katılım durumu" })).toBeNull();
    await waitFor(() => expect(api.fetchMyParticipations).toHaveBeenCalledWith("ALL", 0, expect.anything()));
  });

  it("seçenekler Tümü, Yaklaşan, Geçmiş, İptal edilen etkinlikler sırasındadır", () => {
    renderScreen();
    fireEvent.click(filter());
    const options = within(screen.getByRole("listbox")).getAllByRole("option").map((option) => option.textContent);
    expect(options).toEqual(["Tümü", "Yaklaşan", "Geçmiş", "İptal edilen etkinlikler"]);
  });

  it("seçim URL'ye yazılır; Tümü seçilince durum parametresi kalkar", () => {
    search = "state=CANCELLED";
    renderScreen();
    expect(filter().textContent).toContain("İptal edilen etkinlikler");
    fireEvent.click(filter());
    fireEvent.click(screen.getByRole("option", { name: "Yaklaşan" }));
    expect(replace).toHaveBeenLastCalledWith({ pathname: "/events/mine", query: { state: "UPCOMING" } }, { scroll: false });
    fireEvent.click(filter());
    fireEvent.click(screen.getByRole("option", { name: "Tümü" }));
    expect(replace).toHaveBeenLastCalledWith({ pathname: "/events/mine", query: {} }, { scroll: false });
  });

  it("her durumda aynı yatay katılım kartı kullanılır; tablo ya da kompakt liste çizilmez", async () => {
    search = "state=CANCELLED";
    vi.mocked(api.fetchMyParticipations).mockResolvedValueOnce({
      items: [
        {
          participationId: "55555555-5555-4555-8555-555555555555",
          status: "CANCELLED_BY_EVENT",
          joinedAt: "2026-12-01T10:00:00Z",
          cancelledAt: "2026-12-02T10:00:00Z",
          event: {
            id: "66666666-6666-4666-8666-666666666666",
            organizerId: "22222222-2222-4222-8222-222222222222",
            type: "GAME_NIGHT",
            gameId: null,
            platforms: [],
            title: "İptal edilmiş oyun gecesi",
            startsAt: "2026-12-10T18:00:00Z",
            endsAt: "2026-12-10T20:00:00Z",
            status: "CANCELLED",
            capacity: null,
            participantCount: 0,
            remainingCapacity: null,
            viewerParticipation: null,
            joinable: false
          }
        }
      ],
      page: 0,
      totalItems: 1,
      hasNext: false
    });
    renderScreen();
    const card = await screen.findByRole("article", { name: "İptal edilmiş oyun gecesi" });
    expect(within(card).getByRole("link", { name: /Detaylar/ })).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
  });

  it("durum filtresi ve Etkinlik oluştur aynı kutudadır", () => {
    renderScreen();
    const box = filter().closest("div.rounded-float");
    expect(box).not.toBeNull();
    expect(within(box as HTMLElement).getByRole("link", { name: /Etkinlik oluştur/ })).toBeTruthy();
  });

  it("görünür başlık yoktur; sayfa başlığı yalnız ekran okuyucuya açıktır", () => {
    renderScreen();
    const heading = screen.getByRole("heading", { level: 1, name: "Katılımlarım" });
    expect(heading.className).toContain("sr-only");
  });
});
