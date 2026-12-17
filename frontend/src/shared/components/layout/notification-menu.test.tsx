import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import type { ShellNotification } from "@/shared/hooks/use-shell-notifications";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { NotificationMenu } from "./notification-menu";

const reminder: ShellNotification = {
  id: "n-1",
  title: "Etkinliğin yaklaşıyor",
  body: "“Turnuva” etkinliğinin başlamasına 3 saat kaldı.",
  read: false,
  time: "5 dakika önce"
};

const message: ShellNotification = { id: "n-2", title: "Ayşe sana mesaj gönderdi", body: "1 saat önce", read: true };

function renderMenu(props: Partial<Parameters<typeof NotificationMenu>[0]> = {}) {
  const handlers = { onSelect: vi.fn(), onReadAll: vi.fn(), onOpen: vi.fn() };
  render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <NotificationMenu notifications={[reminder, message]} {...handlers} {...props} />
    </NextIntlClientProvider>
  );
  return handlers;
}

describe("NotificationMenu", () => {
  it("okunmamış sayısını erişilebilir adda verir; açılınca etkinlik metnini ve zamanını gösterir", () => {
    const handlers = renderMenu();
    fireEvent.click(screen.getByRole("button", { name: "Bildirimler, 1 okunmamış" }));
    expect(handlers.onOpen).toHaveBeenCalledTimes(1);
    expect(screen.getByText("“Turnuva” etkinliğinin başlamasına 3 saat kaldı.")).toBeInTheDocument();
    expect(screen.getByText("5 dakika önce")).toBeInTheDocument();
    expect(screen.getByText("Ayşe sana mesaj gönderdi")).toBeInTheDocument();
  });

  it("bildirime tıklamak paneli kapatır ve seçimi sağlayıcıya bildirir", () => {
    const handlers = renderMenu();
    fireEvent.click(screen.getByRole("button", { name: /Bildirimler/ }));
    fireEvent.click(screen.getByRole("button", { name: /Etkinliğin yaklaşıyor/ }));
    expect(handlers.onSelect).toHaveBeenCalledWith("n-1");
    expect(screen.queryByRole("region", { name: "Bildirimler" })).not.toBeInTheDocument();
  });

  it("kompakt başlıkta Bildirimler, yalnız okunmamış ve tümünü okundu yap bulunur", () => {
    const handlers = renderMenu();
    fireEvent.click(screen.getByRole("button", { name: /Bildirimler/ }));
    expect(screen.getByRole("heading", { level: 2, name: "Bildirimler" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Yalnız okunmamış" }));
    expect(screen.queryByText("Ayşe sana mesaj gönderdi")).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tümünü okundu yap" }));
    expect(handlers.onReadAll).toHaveBeenCalledTimes(1);
  });

  it("çarpı yalnız paneli kapatır; okundu işaretlemez ve odağı zile döndürür", () => {
    const handlers = renderMenu();
    const trigger = screen.getByRole("button", { name: /Bildirimler/ });
    fireEvent.click(trigger);
    fireEvent.click(screen.getByRole("button", { name: "Bildirimleri kapat" }));
    expect(screen.queryByRole("region", { name: "Bildirimler" })).not.toBeInTheDocument();
    expect(handlers.onSelect).not.toHaveBeenCalled();
    expect(handlers.onReadAll).not.toHaveBeenCalled();
    expect(trigger).toHaveFocus();
  });

  it("bildirim yoksa dürüst boş durum gösterir", () => {
    renderMenu({ notifications: [] });
    fireEvent.click(screen.getByRole("button", { name: "Bildirimler" }));
    expect(screen.getByText("Henüz bildirim yok")).toBeInTheDocument();
    expect(screen.getByText("Yeni bildirimlerin burada görünecek.")).toBeInTheDocument();
  });
});
