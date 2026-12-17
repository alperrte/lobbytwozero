import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import {
  EMPTY_SHELL_NOTIFICATIONS,
  type ShellNotifications
} from "@/shared/providers/shell-notifications-context";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { NotificationMenu } from "./notification-menu";

vi.mock("next/navigation", () => ({
  usePathname: () => "/tr",
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

function state(overrides: Partial<ShellNotifications> = {}): ShellNotifications {
  return {
    ...EMPTY_SHELL_NOTIFICATIONS,
    status: "ready",
    onOpen: vi.fn(),
    loadMore: vi.fn(),
    markRead: vi.fn(),
    markAllRead: vi.fn(),
    retry: vi.fn(),
    ...overrides
  };
}

function renderMenu(notifications: ShellNotifications) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <NotificationMenu notifications={notifications} />
    </NextIntlClientProvider>
  );
}

const reminder = {
  id: "n-1",
  title: "Etkinliğin yaklaşıyor",
  body: "“Turnuva” etkinliğinin başlamasına 3 saat kaldı.",
  read: false,
  time: "5 dakika önce",
  href: { pathname: "/events/[eventId]", params: { eventId: "e-1" } } as const
};

describe("NotificationMenu", () => {
  it("okunmamış sayısını rozet ve erişilebilir adla gösterir; panel açılınca listeyi tazeler", () => {
    const notifications = state({ unreadCount: 3, items: [reminder] });
    renderMenu(notifications);
    const trigger = screen.getByRole("button", { name: "Bildirimler, 3 okunmamış" });
    expect(trigger).toHaveTextContent("3");
    fireEvent.click(trigger);
    expect(notifications.onOpen).toHaveBeenCalledTimes(1);
    expect(screen.getByText(reminder.body)).toBeInTheDocument();
    expect(screen.getByText("5 dakika önce")).toBeInTheDocument();
  });

  it("100 ve üstü okunmamışı 99+ olarak gösterir; sıfırda rozet yoktur", () => {
    const { rerender } = renderMenu(state({ unreadCount: 100 }));
    expect(screen.getByRole("button", { name: "Bildirimler, 100 okunmamış" })).toHaveTextContent("99+");
    rerender(
      <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
        <NotificationMenu notifications={state()} />
      </NextIntlClientProvider>
    );
    expect(screen.getByRole("button", { name: "Bildirimler" })).toHaveTextContent("");
  });

  it("bildirime tıklamak onu okundu yapar ve etkinlik detayına bağlanır", () => {
    const notifications = state({ unreadCount: 1, items: [reminder] });
    renderMenu(notifications);
    fireEvent.click(screen.getByRole("button", { name: /Bildirimler/ }));
    const link = screen.getByRole("link", { name: /Etkinliğin yaklaşıyor/ });
    expect(link).toHaveAttribute("href", "/tr/etkinlikler/e-1");
    fireEvent.click(link);
    expect(notifications.markRead).toHaveBeenCalledWith("n-1");
  });

  it("panelin üstünde Bildirimler başlığı ve tümünü okundu say düğmesi bulunur", () => {
    renderMenu(state({ unreadCount: 1, items: [reminder] }));
    fireEvent.click(screen.getByRole("button", { name: /Bildirimler/ }));
    expect(screen.getByRole("heading", { level: 2, name: "Bildirimler" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Tümünü okundu say" })).toBeInTheDocument();
  });

  it("çarpı yalnız paneli kapatır; okundu işaretlemez ve odağı zile döndürür", () => {
    const notifications = state({ unreadCount: 1, items: [reminder] });
    renderMenu(notifications);
    const trigger = screen.getByRole("button", { name: /Bildirimler/ });
    fireEvent.click(trigger);
    fireEvent.click(screen.getByRole("button", { name: "Bildirimleri kapat" }));
    expect(screen.queryByRole("region", { name: "Bildirimler" })).not.toBeInTheDocument();
    expect(notifications.markRead).not.toHaveBeenCalled();
    expect(notifications.markAllRead).not.toHaveBeenCalled();
    expect(trigger).toHaveFocus();
  });

  it("tümünü okundu sayar ve sonraki sayfayı ister", () => {
    const notifications = state({ unreadCount: 2, items: [reminder], hasMore: true });
    renderMenu(notifications);
    fireEvent.click(screen.getByRole("button", { name: /Bildirimler/ }));
    fireEvent.click(screen.getByRole("button", { name: "Tümünü okundu say" }));
    fireEvent.click(screen.getByRole("button", { name: "Daha fazla göster" }));
    expect(notifications.markAllRead).toHaveBeenCalledTimes(1);
    expect(notifications.loadMore).toHaveBeenCalledTimes(1);
  });

  it("oturum yoksa giriş çağrısı, boşsa dürüst boş durum, hata varsa yeniden deneme gösterir", () => {
    const { unmount } = renderMenu(state({ status: "signedOut" }));
    fireEvent.click(screen.getByRole("button", { name: "Bildirimler" }));
    expect(screen.getByText("Bildirimlerini görmek için giriş yap.")).toBeInTheDocument();
    unmount();

    const empty = renderMenu(state());
    fireEvent.click(screen.getByRole("button", { name: "Bildirimler" }));
    expect(screen.getByText("Kayıtlı olduğun etkinliklerle ilgili bildirimler burada görünür.")).toBeInTheDocument();
    empty.unmount();

    const failed = state({ status: "error" });
    renderMenu(failed);
    fireEvent.click(screen.getByRole("button", { name: "Bildirimler" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Bildirimler yüklenemedi.");
    fireEvent.click(screen.getByRole("button", { name: "Tekrar dene" }));
    expect(failed.retry).toHaveBeenCalledTimes(1);
  });
});
