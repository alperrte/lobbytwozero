import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { NotificationMenu } from "@/shared/components/layout/notification-menu";
import { useShellNotifications } from "@/shared/hooks/use-shell-notifications";
import { viewConversation } from "@/shared/lib/notifications/viewing";

const api = { list: vi.fn(), markRead: vi.fn(), markAllRead: vi.fn() };
vi.mock("../services/notification-api", () => ({ notificationApi: api }));
const alerts = { playChime: vi.fn(), showBrowserNotification: vi.fn(), askPermission: vi.fn(), claimAlert: vi.fn() };
vi.mock("../services/alerts", () => alerts);

let session: { status: string; me: { accountId: string } | null };
vi.mock("@/features/auth", () => ({ useSession: () => session }));
vi.mock("@/features/social", () => ({
  fetchProfileCards: async () => new Map([["u-deniz", { userId: "u-deniz", username: "deniz", displayName: "Deniz", avatarPath: null }]])
}));

const push = vi.fn();
vi.mock("next/navigation", () => ({
  usePathname: () => "/tr",
  useRouter: () => ({ push, replace: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

const { NotificationProvider } = await import("./notification-provider");

const record = (over: Record<string, unknown> = {}) => ({
  id: "n1",
  type: "MESSAGE",
  subjectId: "c1",
  conversationType: "DIRECT",
  actorId: "u-deniz",
  count: 3,
  read: false,
  createdAt: new Date().toISOString(),
  updatedAt: new Date().toISOString(),
  ...over
});

function Bell() {
  const notifications = useShellNotifications();
  return (
    <NotificationMenu
      notifications={notifications.items}
      onSelect={notifications.select}
      onReadAll={notifications.readAll}
      onOpen={notifications.opened}
    />
  );
}

const renderBell = () =>
  render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <NotificationProvider>
        <Bell />
      </NotificationProvider>
    </NextIntlClientProvider>
  );

const openBell = async () => fireEvent.click(await screen.findByRole("button", { name: "Bildirimler, 1 okunmamış" }));

describe("NotificationProvider", () => {
  beforeEach(() => {
    session = { status: "authenticated", me: { accountId: "me" } };
    push.mockReset();
    for (const fn of Object.values(api)) fn.mockReset().mockResolvedValue(undefined);
    for (const fn of Object.values(alerts)) fn.mockReset();
    alerts.claimAlert.mockReturnValue(true);
    api.list.mockResolvedValue({ items: [record()] });
  });

  it("bildirimi kişinin adıyla gösterir; tıklayınca okundu yapıp sohbete götürür", async () => {
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /Deniz sana 3 mesaj gönderdi/ }));

    expect(api.markRead).toHaveBeenCalledWith("n1");
    expect(push.mock.calls[0]?.[0]).toBe("/tr/mesajlar?c=c1");
    expect(screen.getByRole("button", { name: "Bildirimler" })).toBeInTheDocument();
  });

  it("arkadaşlık isteği ve kabulü kendi metniyle gösterilir ve ilgili sayfaya götürür", async () => {
    api.list.mockResolvedValue({
      items: [
        record({ id: "n2", type: "FRIEND_REQUEST", subjectId: "u-deniz", conversationType: undefined, count: 1 }),
        record({ id: "n3", type: "FRIEND_REQUEST_ACCEPTED", subjectId: "u-deniz", conversationType: undefined, count: 1, read: true })
      ]
    });
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /Deniz sana arkadaşlık isteği gönderdi/ }));
    expect(push.mock.calls[0]?.[0]).toBe("/tr/arkadaslar/istekler");

    fireEvent.click(await screen.findByRole("button", { name: "Bildirimler" }));
    fireEvent.click(await screen.findByRole("button", { name: /Deniz arkadaşlık isteğini kabul etti/ }));
    expect(push.mock.calls[1]?.[0]).toBe("/tr/arkadaslar");
  });

  it("etkinlik bildirimi kendi metniyle gösterilir; tıklayınca okundu yapıp etkinlik detayına götürür", async () => {
    api.list.mockResolvedValue({
      items: [
        record({
          id: "n4",
          type: "EVENT_CANCELLED",
          subjectId: "e-1",
          conversationType: undefined,
          actorId: "u-organizer",
          count: 1,
          event: { title: "Turnuva" }
        })
      ]
    });
    renderBell();
    await openBell();
    expect(screen.getByText("“Turnuva” etkinliği iptal edildi.")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Etkinlik iptal edildi/ }));

    expect(api.markRead).toHaveBeenCalledWith("n4");
    expect(push.mock.calls[0]?.[0]).toBe("/tr/etkinlikler/e-1");
  });

  const community = (over: Record<string, unknown>) =>
    record({ subjectId: "p-1", conversationType: undefined, count: 1, community: { postId: "p-1" }, ...over });

  it("yukarı oy bildirimi oy vereni ve diğerlerini gösterir; tıklayınca okundu yapıp gönderiyi açar", async () => {
    api.list.mockResolvedValue({ items: [community({ id: "n5", type: "POST_UPVOTED", count: 3 })] });
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /^Deniz ve 2 kişi daha gönderini beğendi\./ }));

    expect(api.markRead).toHaveBeenCalledWith("n5");
    expect(push.mock.calls[0]?.[0]).toBe("/tr/topluluk/gonderi/p-1");
  });

  it("aşağı oy bildirimi oy vereni göstermez; metin 'Bir kullanıcı gönderini beğenmedi.'", async () => {
    api.list.mockResolvedValue({ items: [community({ id: "n6", type: "POST_DOWNVOTED", actorId: null })] });
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /Bir kullanıcı gönderini beğenmedi\./ }));

    expect(screen.queryByText(/Deniz/)).not.toBeInTheDocument();
    expect(push.mock.calls[0]?.[0]).toBe("/tr/topluluk/gonderi/p-1");
  });

  it("yorum bildirimi doğrudan yoruma götürür; yanıt kendi metniyle gösterilir", async () => {
    api.list.mockResolvedValue({
      items: [community({ id: "n7", type: "POST_COMMENTED", community: { postId: "p-1", commentId: "c-9", reply: false } })]
    });
    const view = renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /Deniz gönderine yorum yaptı/ }));
    expect(push.mock.calls[0]?.[0]).toBe("/tr/topluluk/gonderi/p-1?comment=c-9");
    view.unmount();

    api.list.mockResolvedValue({
      items: [community({ id: "n8", type: "POST_COMMENTED", community: { postId: "p-1", commentId: "c-10", reply: true } })]
    });
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /Deniz yorumuna yanıt verdi/ }));
    expect(push.mock.calls[1]?.[0]).toBe("/tr/topluluk/gonderi/p-1?comment=c-10");
  });

  it("aynı gönderiye gelen her yorum ayrı bildirimdir; her biri kendi yorumunu açar", async () => {
    api.list.mockResolvedValue({
      items: [
        community({ id: "c3", type: "POST_COMMENTED", community: { postId: "p-1", commentId: "k-3", reply: false } }),
        community({ id: "c2", type: "POST_COMMENTED", community: { postId: "p-1", commentId: "k-2", reply: false } }),
        community({ id: "c1", type: "POST_COMMENTED", community: { postId: "p-1", commentId: "k-1", reply: false } })
      ]
    });
    renderBell();
    fireEvent.click(await screen.findByRole("button", { name: "Bildirimler, 3 okunmamış" }));
    const rows = await screen.findAllByRole("button", { name: /^Deniz gönderine yorum yaptı\./ });
    expect(rows).toHaveLength(3);
    fireEvent.click(rows[1] as HTMLElement);
    expect(api.markRead).toHaveBeenCalledWith("c2");
    expect(push.mock.calls[0]?.[0]).toBe("/tr/topluluk/gonderi/p-1?comment=k-2");
  });

  const CONTENT = "33333333-3333-4333-8333-333333333333";
  const news = (over: Record<string, unknown>) =>
    record({ subjectId: CONTENT, conversationType: undefined, count: 1, news: { contentId: CONTENT }, ...over });

  it("haber yukarı oy bildirimi okunmamış sayısına girer; tıklayınca okundu yapıp Topluluk → Haberler detayını açar", async () => {
    api.list.mockResolvedValue({ items: [news({ id: "h1", type: "NEWS_UPVOTED", count: 2 })] });
    renderBell();
    fireEvent.click(await screen.findByRole("button", { name: "Bildirimler, 1 okunmamış" }));
    fireEvent.click(await screen.findByRole("button", { name: /^Deniz ve 1 kişi daha haberine yukarı oy verdi\./ }));

    expect(api.markRead).toHaveBeenCalledWith("h1");
    expect(push.mock.calls[0]?.[0]).toBe(`/tr/topluluk/haberler/${CONTENT}`);
  });

  it("haber yorum bildirimi hedef yoruma götürür; yanıt kendi metniyle gösterilir", async () => {
    api.list.mockResolvedValue({ items: [news({ id: "h2", type: "NEWS_COMMENTED", news: { contentId: CONTENT, commentId: "k-1", reply: false } })] });
    const view = renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /^Deniz haberine yorum yaptı\./ }));
    expect(api.markRead).toHaveBeenCalledWith("h2");
    expect(push.mock.calls[0]?.[0]).toBe(`/tr/topluluk/haberler/${CONTENT}?comment=k-1`);
    view.unmount();

    api.list.mockResolvedValue({ items: [news({ id: "h3", type: "NEWS_COMMENTED", news: { contentId: CONTENT, commentId: "k-2", reply: true } })] });
    renderBell();
    await openBell();
    fireEvent.click(await screen.findByRole("button", { name: /^Deniz haberdeki yorumuna yanıt verdi\./ }));
    expect(push.mock.calls[1]?.[0]).toBe(`/tr/topluluk/haberler/${CONTENT}?comment=k-2`);
  });

  it("grup bildirimi ve tekil mesaj ayrı metinle gösterilir; tümü okundu yapılır", async () => {
    api.list.mockResolvedValue({ items: [record({ conversationType: "GROUP", count: 1 })] });
    renderBell();
    await openBell();
    expect(await screen.findByText("Deniz bir grupta mesaj gönderdi")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Tümünü okundu yap" }));

    expect(api.markAllRead).toHaveBeenCalledWith();
    expect(screen.getByRole("button", { name: "Bildirimler" })).toBeInTheDocument();
  });

  it("yalnız okunmamışlar görünümü okunanı gizler", async () => {
    api.list.mockResolvedValue({ items: [record(), record({ id: "n2", subjectId: "c2", count: 1, read: true })] });
    renderBell();
    await openBell();
    expect(await screen.findByText("Deniz sana mesaj gönderdi")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Yalnız okunmamış" }));

    expect(screen.queryByText("Deniz sana mesaj gönderdi")).not.toBeInTheDocument();
    expect(screen.getByText("Deniz sana 3 mesaj gönderdi")).toBeInTheDocument();
  });

  it("ekranda açık sohbetin bildirimi kendiliğinden okunur", async () => {
    const leave = viewConversation("c1");
    renderBell();

    await waitFor(() => expect(api.markAllRead).toHaveBeenCalledWith("c1"));
    expect(screen.getByRole("button", { name: "Bildirimler" })).toBeInTheDocument();
    act(() => leave());
  });

  /** Sekme görünür olunca sağlayıcı listeyi yeniden çeker. */
  const nextPoll = () => act(async () => void document.dispatchEvent(new Event("visibilitychange")));

  it("ilk yüklemede ses çalmaz; yeni mesaj gelince bir kez uyarır", async () => {
    renderBell();
    await screen.findByRole("button", { name: "Bildirimler, 1 okunmamış" });
    await nextPoll();
    expect(alerts.playChime).not.toHaveBeenCalled();

    api.list.mockResolvedValue({ items: [record({ count: 4 })] });
    await nextPoll();

    await waitFor(() => expect(alerts.showBrowserNotification).toHaveBeenCalledTimes(1));
    expect(alerts.showBrowserNotification.mock.calls[0]?.[0]).toBe("Deniz sana 4 mesaj gönderdi");
    expect(alerts.playChime).toHaveBeenCalledTimes(1);
    expect(alerts.claimAlert).toHaveBeenCalledWith("n1:4");
  });

  it("başka sekme uyardıysa ve ekranda açık sohbet için uyarmaz", async () => {
    renderBell();
    await screen.findByRole("button", { name: "Bildirimler, 1 okunmamış" });

    alerts.claimAlert.mockReturnValue(false);
    api.list.mockResolvedValue({ items: [record({ count: 4 })] });
    await nextPoll();

    alerts.claimAlert.mockReturnValue(true);
    const leave = viewConversation("c2");
    api.list.mockResolvedValue({ items: [record({ id: "n2", subjectId: "c2" }), record({ count: 4 })] });
    await nextPoll();

    expect(alerts.playChime).not.toHaveBeenCalled();
    act(() => leave());
  });

  it("zil ilk açıldığında tarayıcı bildirimi izni istenir", async () => {
    renderBell();
    await openBell();
    expect(alerts.askPermission).toHaveBeenCalled();
  });

  it("misafirde istek atılmaz", () => {
    session = { status: "guest", me: null };
    renderBell();
    expect(api.list).not.toHaveBeenCalled();
  });
});
