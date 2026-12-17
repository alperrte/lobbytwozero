import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { DIRECT_ID, ME, PEER, conversation, message, summary } from "../services/messaging-mock-data";

const api = {
  presence: vi.fn(async () => ({ online: [] })),
  typing: vi.fn(async () => undefined),
  listConversations: vi.fn(),
  getConversation: vi.fn(),
  history: vi.fn(),
  pins: vi.fn(),
  markRead: vi.fn()
};
vi.mock("../services/messaging-api", () => ({ messagingApi: api }));
vi.mock("../services/messaging-stream", () => ({ openMessagingStream: () => () => undefined }));
vi.mock("../services/voice-recorder", () => ({ voiceMimeType: () => null, startVoiceRecording: vi.fn() }));

let session: { status: string; me: { accountId: string } | null };
vi.mock("@/features/auth", () => ({ useSession: () => session }));
vi.mock("@/features/social", () => ({
  fetchProfileCards: async () => new Map([[PEER, { userId: PEER, username: "deniz", displayName: "Deniz", avatarPath: null }]]),
  socialApi: { listFriends: vi.fn(async () => ({ items: [], nextCursor: null })) }
}));

let path = "/tr/oyunlar";
vi.mock("next/navigation", () => ({
  usePathname: () => path,
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

const { MessagesDock } = await import("./messages-dock");

const KEY = `ltz.messages.dock.${ME}`;
const renderDock = () =>
  render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <MessagesDock />
    </NextIntlClientProvider>
  );

describe("MessagesDock", () => {
  beforeEach(() => {
    sessionStorage.clear();
    path = "/tr/oyunlar";
    session = { status: "authenticated", me: { accountId: ME } };
    for (const fn of Object.values(api)) fn.mockReset();
    api.presence.mockResolvedValue({ online: [] });
    api.listConversations.mockResolvedValue({ items: [summary({ unreadCount: 2, lastMessage: message({ seq: 2, body: "naber" }) })], nextCursor: null });
    api.getConversation.mockResolvedValue(conversation());
    api.history.mockResolvedValue({ items: [message({ seq: 2, body: "naber" })], hasMore: false });
    api.pins.mockResolvedValue({ items: [] });
    api.markRead.mockResolvedValue({ conversationId: DIRECT_ID, lastReadSeq: 2, unreadCount: 0 });
    Element.prototype.scrollTo = vi.fn();
    sessionStorage.setItem(KEY, JSON.stringify([{ id: DIRECT_ID, title: "Deniz" }]));
  });

  it("küçültülen sohbet barda okunmamışıyla durur; açılır, küçülür, kapanır", async () => {
    renderDock();
    const bar = await screen.findByRole("button", { name: /^Deniz sohbetini aç/ });
    expect(await within(bar).findByText("2")).toBeInTheDocument();
    expect(api.markRead).not.toHaveBeenCalled();

    fireEvent.click(bar);
    const window = await screen.findByRole("region", { name: "Deniz" });
    expect(await within(window).findByText("naber")).toBeInTheDocument();
    await waitFor(() => expect(api.markRead).toHaveBeenCalledWith(DIRECT_ID, 2));

    fireEvent.click(within(window).getByRole("button", { name: "Sohbeti küçült" }));
    expect(screen.queryByRole("region", { name: "Deniz" })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Deniz sohbetini kapat" }));
    expect(screen.queryByRole("button", { name: /^Deniz sohbetini/ })).not.toBeInTheDocument();
    expect(JSON.parse(sessionStorage.getItem(KEY)!)).toEqual([]);
  });

  it("mesajlar sayfasında ve misafirde çizilmez, istek atmaz", () => {
    path = "/tr/mesajlar";
    const onMessages = renderDock();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
    onMessages.unmount();

    path = "/tr/oyunlar";
    session = { status: "guest", me: null };
    renderDock();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
    expect(api.listConversations).not.toHaveBeenCalled();
  });
});
