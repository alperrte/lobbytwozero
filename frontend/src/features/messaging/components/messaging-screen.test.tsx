import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { DIRECT_ID, GROUP_ID, ME, OTHER, PEER, conversation, message, summary } from "../services/messaging-mock-data";
import type { StreamHandlers } from "../services/messaging-stream";
import type { Message } from "../types/messaging.types";

const api = {
  presence: vi.fn(),
  typing: vi.fn(),
  renameGroup: vi.fn(),
  addMembers: vi.fn(),
  listConversations: vi.fn(),
  getConversation: vi.fn(),
  openDirect: vi.fn(),
  history: vi.fn(),
  send: vi.fn(),
  markRead: vi.fn(),
  react: vi.fn(),
  unreact: vi.fn(),
  remove: vi.fn(),
  forward: vi.fn(),
  reads: vi.fn(),
  reactions: vi.fn(),
  pinConversation: vi.fn(),
  pins: vi.fn(),
  pinMessage: vi.fn(),
  createGroup: vi.fn(),
  upload: vi.fn(),
  muteConversation: vi.fn(),
  clearConversation: vi.fn(),
  media: vi.fn(),
  search: vi.fn()
};
vi.mock("../services/messaging-api", () => ({ messagingApi: api }));

let stream: StreamHandlers | null = null;
vi.mock("../services/messaging-stream", () => ({
  openMessagingStream: (handlers: StreamHandlers) => {
    stream = handlers;
    return () => {
      stream = null;
    };
  }
}));

const voice = { supported: null as string | null, stop: vi.fn(), cancel: vi.fn() };
vi.mock("../services/voice-recorder", () => ({
  voiceMimeType: () => voice.supported,
  startVoiceRecording: async () => ({ stop: voice.stop, cancel: voice.cancel })
}));

vi.mock("@/features/auth", () => ({
  useRequireSession: () => ({ status: "authenticated", me: { accountId: ME } })
}));

vi.mock("@/features/social", () => ({
  searchPeople: vi.fn(async () => [
    { profile: { userId: "u-can", username: "cany", displayName: "Can", avatarPath: null, avatarSeed: "u-can" } }
  ]),
  fetchProfileCards: async (ids: readonly string[]) =>
    new Map(
      ids
        .filter((id) => id === PEER || id === OTHER)
        .map((id) => [id, { userId: id, username: id === PEER ? "deniz" : "ece", displayName: id === PEER ? "Deniz" : "Ece", avatarPath: null }])
    ),
  getRelationship: vi.fn(async () => ({ userId: "x", status: "NONE", requestId: null })),
  socialApi: {
    listFriends: vi.fn(async () => ({
      items: [
        { friendId: PEER, since: "2026-01-01T00:00:00Z" },
        { friendId: OTHER, since: "2026-01-02T00:00:00Z" }
      ],
      nextCursor: null
    }))
  }
}));

let search = new URLSearchParams();
const replace = vi.fn();
const push = vi.fn();
vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/mesajlar",
  useSearchParams: () => search,
  useRouter: () => ({ replace, push, prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

const { MessagingScreen } = await import("./messaging-screen");

function renderScreen() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul" now={new Date("2026-11-20T12:00:00Z")}>
      <MessagingScreen />
    </NextIntlClientProvider>
  );
}

const lastFromPeer = message({ seq: 2, body: "naber" });

beforeEach(() => {
  for (const fn of Object.values(api)) fn.mockReset();
  sessionStorage.clear();
  api.pins.mockResolvedValue({ items: [] });
  api.presence.mockResolvedValue({ online: [] });
  api.typing.mockResolvedValue(undefined);
  api.media.mockResolvedValue({ items: [], hasMore: false });
  voice.supported = null;
  voice.stop.mockReset();
  voice.cancel.mockReset();
  search = new URLSearchParams();
  replace.mockReset();
  push.mockReset();
  Element.prototype.scrollTo = vi.fn();
  Element.prototype.scrollIntoView = vi.fn();
  api.listConversations.mockResolvedValue({
    items: [
      summary({ lastMessage: lastFromPeer, unreadCount: 100, lastActivityAt: lastFromPeer.createdAt }),
      summary({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı", peerUserId: null, memberCount: 3, lastActivityAt: "2026-11-19T10:00:00Z" })
    ],
    nextCursor: null
  });
  api.getConversation.mockResolvedValue(conversation());
  api.history.mockResolvedValue({ items: [lastFromPeer, message({ seq: 1, senderId: ME, body: "selam", readStatus: "SENT" })], hasMore: false });
  api.markRead.mockResolvedValue({ conversationId: DIRECT_ID, lastReadSeq: 2, unreadCount: 0 });
});

afterEach(() => {
  stream = null;
});

function openDirect() {
  search = new URLSearchParams({ c: DIRECT_ID });
}

/** Açık sohbet bölgesi (liste satırı da son mesajı gösterdiği için metin sorguları buraya daraltılır). */
async function thread() {
  return screen.findByRole("region", { name: "Deniz" });
}

async function bubble(text: string) {
  return (await within(await thread()).findByText(text)).closest<HTMLElement>("[data-message-id]")!;
}

describe("MessagingScreen", () => {
  it("sohbet listesi: ad, son mesaj, 99+ okunmamış ve grup bilgisi", async () => {
    renderScreen();
    const list = await screen.findByRole("region", { name: "Mesajlar" });
    const row = await within(list).findByRole("button", { name: /^Deniz(?! sohbet)/ });
    expect(row).toHaveTextContent("naber");
    expect(within(row).getByText("99+")).toBeInTheDocument();
    expect(within(list).getByRole("button", { name: /^Gece Takımı(?! sohbet)/ })).toHaveTextContent("3 üye");
    expect(screen.getByText("Bir sohbet seç")).toBeInTheDocument();
  });

  it("hazır mesajla gelinen birebir sohbette kutu o metinle açılır ve metin bir kez kullanılır", async () => {
    sessionStorage.setItem(`ltz.message-draft.${PEER}`, "Rift Protocol ilanın için yazıyorum.");
    openDirect();
    renderScreen();
    expect(await within(await thread()).findByDisplayValue("Rift Protocol ilanın için yazıyorum.")).toBeInTheDocument();
    expect(sessionStorage.getItem(`ltz.message-draft.${PEER}`)).toBeNull();
  });

  it("seçilen sohbet adrese yazılmaz, sekmede hatırlanır", async () => {
    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı" }));
    const { unmount } = renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: /^Gece Takımı(?! sohbet)/ }));
    expect(await screen.findByRole("region", { name: "Gece Takımı" })).toBeInTheDocument();
    expect(replace).not.toHaveBeenCalled();
    unmount();

    renderScreen();
    expect(await screen.findByRole("region", { name: "Gece Takımı" })).toBeInTheDocument();
  });

  it("bağlantıyla gelen ?c= sohbeti açar ve adresten silinir", async () => {
    openDirect();
    renderScreen();
    expect(await thread()).toBeInTheDocument();
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/tr/mesajlar", { scroll: false }));
  });

  it("arama ad ve kullanıcı adında yapılır; yazışılmamış arkadaşa tıklayınca sohbet açılır", async () => {
    api.openDirect.mockResolvedValue(conversation({ id: "33333333-3333-4333-8333-333333333333" }));
    renderScreen();
    const friends = await screen.findByRole("region", { name: "Arkadaşların" });
    expect(await within(friends).findByRole("button", { name: /Ece/ })).toBeInTheDocument();
    expect(within(friends).queryByRole("button", { name: /Deniz/ })).not.toBeInTheDocument();

    const search = screen.getByRole("searchbox", { name: "Sohbetlerde ara" });
    fireEvent.change(search, { target: { value: "@deniz" } });
    await waitFor(() => expect(screen.queryByRole("button", { name: /^Gece Takımı(?! sohbet)/ })).not.toBeInTheDocument());
    expect(screen.getByRole("button", { name: /^Deniz(?! sohbet)/ })).toBeInTheDocument();

    fireEvent.change(search, { target: { value: "ece" } });
    fireEvent.click(await screen.findByRole("button", { name: /Ece/ }));
    await waitFor(() => expect(api.openDirect).toHaveBeenCalledWith(OTHER));
  });

  it("sohbet sabitlenince listenin başına gelir; sınır aşılırsa neden gösterilir", async () => {
    api.pinConversation.mockResolvedValueOnce(undefined);
    renderScreen();
    const list = await screen.findByRole("region", { name: "Mesajlar" });
    fireEvent.click(await within(list).findByRole("button", { name: "Gece Takımı sohbetini sabitle" }));
    await waitFor(() => expect(api.pinConversation).toHaveBeenCalledWith(GROUP_ID, true));
    await waitFor(() => expect(within(list).getAllByRole("listitem")[0]).toHaveTextContent("Gece Takımı"));

    api.pinConversation.mockRejectedValueOnce(new ApiHttpError(409, { code: "PINNED_CONVERSATION_LIMIT_REACHED" }));
    fireEvent.click(await within(list).findByRole("button", { name: "Deniz sohbetini sabitle" }));
    expect(await within(list).findByRole("alert")).toHaveTextContent("En fazla 3 sohbet sabitleyebilirsin.");
  });

  it("mesaj sabitlenir, üstte görünür, canlı olayla yenilenir ve kaldırılır", async () => {
    openDirect();
    api.pinMessage.mockResolvedValue(undefined);
    renderScreen();
    const row = await bubble("naber");
    api.pins.mockResolvedValue({ items: [lastFromPeer] });
    fireEvent.click(within(row).getByRole("button", { name: "Deniz mesajı için işlemler" }));
    fireEvent.click(screen.getByRole("menuitem", { name: "Sabitle" }));
    await waitFor(() => expect(api.pinMessage).toHaveBeenCalledWith(DIRECT_ID, lastFromPeer.id, true));
    const pinned = await screen.findByRole("list", { name: "Sabit mesajlar" });
    expect(pinned).toHaveTextContent("naber");
    expect(within(row).getByText("Sabitlenmiş")).toBeInTheDocument();
    fireEvent.click(within(pinned).getByRole("button", { name: /naber/ }));

    fireEvent.click(within(pinned).getByRole("button", { name: "Sabitlemeyi kaldır" }));
    await waitFor(() => expect(api.pinMessage).toHaveBeenCalledWith(DIRECT_ID, lastFromPeer.id, false));

    api.pins.mockResolvedValue({ items: [] });
    act(() => stream?.onEvent({ type: "pins", data: { conversationId: DIRECT_ID } }));
    await waitFor(() => expect(screen.queryByRole("list", { name: "Sabit mesajlar" })).not.toBeInTheDocument());
  });

  it("hiç yazışılmamış birebir sohbet geçmişe düşmez, arkadaş altta kalır", async () => {
    api.listConversations.mockResolvedValue({
      items: [summary({ lastMessage: lastFromPeer }), summary({ id: "77777777-7777-4777-8777-777777777777", peerUserId: OTHER, lastMessage: null })],
      nextCursor: null
    });
    renderScreen();
    const friends = await screen.findByRole("region", { name: "Arkadaşların" });
    expect(await within(friends).findByRole("button", { name: /Ece/ })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Ece sohbetini sabitle" })).not.toBeInTheDocument();
  });

  it("grup, listenin başındaki düğmeyle kurulur", async () => {
    api.createGroup.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Yeni Takım" }));
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: "Grup Oluştur" }));
    const dialog = screen.getByRole("dialog", { name: "Grup oluştur" });
    expect(within(dialog).queryByRole("tab")).not.toBeInTheDocument();
    fireEvent.change(within(dialog).getByRole("textbox", { name: "Grup adı" }), { target: { value: "Yeni Takım" } });
    expect(within(dialog).queryByRole("checkbox")).not.toBeInTheDocument();
    fireEvent.click(await within(dialog).findByRole("button", { name: "Ece kişisini gruba ekle" }));
    fireEvent.change(within(dialog).getByRole("searchbox"), { target: { value: "can" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Ara" }));
    fireEvent.click(await within(dialog).findByRole("button", { name: "Can kişisini gruba ekle" }));
    // Aramadan seçilen de, listeden seçilen de korunur; seçim geri alınabilir.
    fireEvent.click(within(dialog).getByRole("button", { name: "Can kişisini seçimden çıkar" }));
    expect(within(dialog).getByRole("button", { name: "Can kişisini gruba ekle" })).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole("button", { name: "Grubu Kur" }));
    await waitFor(() => expect(api.createGroup).toHaveBeenCalledWith("Yeni Takım", [OTHER]));
  });

  it("grup formu boş gönderilince iki hata birlikte görünür ve düzeltildikçe kalkar", async () => {
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: "Grup Oluştur" }));
    const dialog = screen.getByRole("dialog", { name: "Grup oluştur" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Grubu Kur" }));

    const name = within(dialog).getByRole("textbox", { name: "Grup adı" });
    expect(name).toHaveAccessibleDescription(/Grup adı boş olamaz\./);
    expect(name).toHaveAttribute("aria-invalid", "true");
    expect(within(dialog).getByText("En az bir üye seç.")).toBeInTheDocument();
    expect(api.createGroup).not.toHaveBeenCalled();

    fireEvent.change(name, { target: { value: "Ekip" } });
    expect(within(dialog).queryByText("Grup adı boş olamaz.")).not.toBeInTheDocument();
    expect(within(dialog).getByText("4/100")).toBeInTheDocument();
    fireEvent.click(await within(dialog).findByRole("button", { name: "Ece kişisini gruba ekle" }));
    expect(within(dialog).queryByText("En az bir üye seç.")).not.toBeInTheDocument();
  });

  it("açık sohbet geçmişi çizer, okundu işaretler ve okunmamışı sıfırlar", async () => {
    openDirect();
    renderScreen();
    const thread = await screen.findByRole("region", { name: "Deniz" });
    expect(await within(thread).findByText("naber")).toBeInTheDocument();
    expect(within(thread).getByText("Gönderildi")).toBeInTheDocument();
    await waitFor(() => expect(api.markRead).toHaveBeenCalledWith(DIRECT_ID, 2));
    await waitFor(() => expect(screen.queryByText("99+")).not.toBeInTheDocument());
  });

  it("görsel sonradan yüklenince alttaki kullanıcı en altta kalır", async () => {
    openDirect();
    const photo = message({
      seq: 3,
      type: "IMAGE",
      body: null,
      attachment: {
        id: "a1",
        url: `/api/v1/messaging/conversations/${DIRECT_ID}/attachments/${ME}`,
        mimeType: "image/png",
        sizeBytes: 10,
        width: 320,
        height: 200,
        frameCount: null,
        durationMs: null,
        waveform: null
      }
    });
    api.history.mockResolvedValue({ items: [photo, lastFromPeer], hasMore: false });
    renderScreen();
    const image = await within(await thread()).findByRole("img", { name: "Gönderilen görsel" });
    const scroller = image.closest<HTMLElement>("[data-thread-scroll]")!;
    Object.defineProperty(scroller, "scrollHeight", { configurable: true, value: 990 });
    scroller.scrollTop = 400;

    fireEvent.load(image);

    expect(scroller.scrollTop).toBe(990);

    fireEvent.click(within(await thread()).getByRole("button", { name: "Görseli büyüt" }));
    const viewer = screen.getByRole("dialog", { name: "Görsel görüntüleyici" });
    expect(within(viewer).getByRole("img", { name: "Gönderilen görsel" })).toBeInTheDocument();
    fireEvent.click(within(viewer).getByRole("button", { name: "Kapat" }));
    expect(screen.queryByRole("dialog", { name: "Görsel görüntüleyici" })).not.toBeInTheDocument();
  });

  it("gönderim iyimserdir; başarısızsa aynı clientMessageId ile tekrar denenir", async () => {
    openDirect();
    api.send.mockRejectedValueOnce(new TypeError("ağ"));
    renderScreen();
    await bubble("naber");
    const input = screen.getByRole("textbox", { name: "Mesaj yaz" });
    fireEvent.change(input, { target: { value: "gg wp 🎮" } });
    fireEvent.keyDown(input, { key: "Enter" });

    expect(await within(await thread()).findByText("gg wp 🎮")).toBeInTheDocument();
    expect(input).toHaveValue("");
    expect(await screen.findByText("Bağlantı kurulamadı. İnternetini kontrol et.")).toBeInTheDocument();
    const first = api.send.mock.calls[0][1];
    expect(first).toEqual({ clientMessageId: expect.stringMatching(/^[A-Za-z0-9_-]+$/), body: "gg wp 🎮" });

    const saved = message({ seq: 3, senderId: ME, body: "gg wp 🎮", clientMessageId: first.clientMessageId, readStatus: "SENT" });
    api.send.mockResolvedValueOnce(saved);
    fireEvent.click(screen.getByRole("button", { name: "Tekrar dene" }));
    await waitFor(() => expect(screen.queryByText("Gönderilemedi")).not.toBeInTheDocument());
    expect(api.send.mock.calls[1][1]).toEqual(first);
    expect(within(await thread()).getAllByText("gg wp 🎮")).toHaveLength(1);
  });

  it("canlı akış: gelen mesaj eklenir, read olayı kendi mesajını Okundu yapar", async () => {
    openDirect();
    renderScreen();
    await bubble("naber");
    act(() => stream?.onEvent({ type: "message", data: message({ seq: 3, body: "yeni geldi" }) }));
    expect(await within(await thread()).findByText("yeni geldi")).toBeInTheDocument();
    act(() =>
      stream?.onEvent({ type: "read", data: { conversationId: DIRECT_ID, readerId: PEER, readUpToSeq: 1, readAt: null, allReadUpToSeq: 1 } })
    );
    expect(await screen.findByText("Okundu")).toBeInTheDocument();
  });

  it("menü: tepki, benden sil ve herkesten sil farklı onay metinleriyle", async () => {
    openDirect();
    const mine: Message = message({ seq: 3, senderId: ME, body: "silinecek", readStatus: "SENT", deletableForEveryoneUntil: "2999-01-01T00:00:00Z" });
    api.history.mockResolvedValue({ items: [mine, lastFromPeer], hasMore: false });
    api.react.mockResolvedValue({ summary: [{ emoji: "❤️", count: 1 }], mine: "❤️" });
    api.remove.mockResolvedValue(undefined);
    renderScreen();

    const peerRow = await bubble("naber");
    fireEvent.click(within(peerRow).getByRole("button", { name: "Deniz mesajı için işlemler" }));
    const peerMenu = screen.getByRole("menu", { name: "Mesaj işlemleri" });
    expect(within(peerMenu).queryByRole("menuitem", { name: "Herkesten sil" })).not.toBeInTheDocument();
    fireEvent.click(within(peerMenu).getByRole("menuitemradio", { name: "❤️ ile tepki ver" }));
    await waitFor(() => expect(api.react).toHaveBeenCalledWith(DIRECT_ID, lastFromPeer.id, "❤️"));
    expect(await within(peerRow).findByRole("button", { name: "❤️ 1 tepki" })).toHaveAttribute("aria-pressed", "true");

    const mineRow = await bubble("silinecek");
    fireEvent.click(within(mineRow).getByRole("button", { name: /mesajı için işlemler/ }));
    fireEvent.click(screen.getByRole("menuitem", { name: "Benden sil" }));
    expect(await screen.findByText("Mesaj senden silinsin mi?")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Vazgeç" }));

    fireEvent.click(within(mineRow).getByRole("button", { name: /mesajı için işlemler/ }));
    fireEvent.click(screen.getByRole("menuitem", { name: "Herkesten sil" }));
    expect(await screen.findByText("Mesaj herkesten silinsin mi?")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Herkesten Sil" }));
    await waitFor(() => expect(api.remove).toHaveBeenCalledWith(DIRECT_ID, mine.id, "everyone"));
    expect(await within(await thread()).findByText("Bu mesaj silindi")).toBeInTheDocument();
  });

  it("yanıtla: alıntı çubuğu görünür ve gönderim yanıt hedefini taşır", async () => {
    openDirect();
    api.send.mockImplementation(async (_id: string, input: { clientMessageId: string; body: string }) =>
      message({ seq: 9, senderId: ME, body: input.body, clientMessageId: input.clientMessageId })
    );
    renderScreen();
    const row = await bubble("naber");
    fireEvent.click(within(row).getByRole("button", { name: "Deniz mesajı için işlemler" }));
    fireEvent.click(screen.getByRole("menuitem", { name: "Yanıtla" }));
    expect(screen.getByText("Deniz kişisine yanıt")).toBeInTheDocument();
    const input = screen.getByRole("textbox", { name: "Mesaj yaz" });
    fireEvent.change(input, { target: { value: "iyiyim" } });
    fireEvent.click(screen.getByRole("button", { name: "Gönder" }));
    await waitFor(() => expect(api.send).toHaveBeenCalled());
    expect(api.send.mock.calls[0][1]).toMatchObject({ body: "iyiyim", replyToMessageId: lastFromPeer.id });
    expect(screen.queryByText("Deniz kişisine yanıt")).not.toBeInTheDocument();
  });

  it("sesli mesaj: kaydedip gönderir; vazgeçince bir şey gitmez", async () => {
    openDirect();
    voice.supported = "audio/webm;codecs=opus";
    const blob = new Blob(["ses"], { type: "audio/webm" });
    voice.stop.mockResolvedValue({ blob, waveform: [1, 2], durationMs: 3000 });
    const attachment = { id: "v1", url: "x", mimeType: "audio/webm", sizeBytes: 3, width: null, height: null, frameCount: null, durationMs: 3000, waveform: [1, 2] };
    api.upload.mockReturnValue({ promise: Promise.resolve(attachment), abort: vi.fn() });
    api.send.mockImplementation(async (_id: string, input: { clientMessageId: string }) =>
      message({ seq: 9, senderId: ME, type: "VOICE", body: null, clientMessageId: input.clientMessageId })
    );
    URL.createObjectURL = vi.fn(() => "blob:ses");
    URL.revokeObjectURL = vi.fn();
    renderScreen();
    await bubble("naber");

    fireEvent.click(screen.getByRole("button", { name: "Sesli mesaj kaydet" }));
    fireEvent.click(await screen.findByRole("button", { name: "Kaydı sil" }));
    expect(voice.cancel).toHaveBeenCalled();
    expect(api.upload).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole("button", { name: "Sesli mesaj kaydet" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sesli mesajı gönder" }));
    await waitFor(() => expect(api.upload).toHaveBeenCalledWith(DIRECT_ID, blob, expect.any(Function), [1, 2]));
    await waitFor(() => expect(api.send).toHaveBeenCalled());
    expect(api.send.mock.calls[0][1]).toMatchObject({ attachmentId: "v1" });
    expect(await screen.findByRole("button", { name: "Sesli mesaj kaydet" })).toBeInTheDocument();
  });

  it("sohbet başlığındaki ad karşı tarafın profiline götürür", async () => {
    openDirect();
    renderScreen();
    const region = await thread();
    expect(await within(region).findByRole("link", { name: "Deniz" })).toHaveAttribute("href", expect.stringContaining(PEER));
  });

  it("grupta gönderen adı ve üye listesindeki kişi profile götürür; grup adı üyeleri açar", async () => {
    search = new URLSearchParams({ c: GROUP_ID });
    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı" }));
    api.history.mockResolvedValue({ items: [message({ seq: 3, conversationId: GROUP_ID, body: "selam ekip" })], hasMore: false });
    renderScreen();
    const region = await screen.findByRole("region", { name: "Gece Takımı" });
    expect(await within(region).findByRole("link", { name: "Deniz" })).toHaveAttribute("href", expect.stringContaining(PEER));

    fireEvent.click(within(region).getByRole("button", { name: "Gece Takımı" }));
    const panel = await screen.findByRole("complementary", { name: "Ayrıntılar" });
    expect(await within(panel).findByRole("link", { name: "Deniz" })).toHaveAttribute("href", expect.stringContaining(PEER));
  });

  async function openDetails() {
    openDirect();
    renderScreen();
    fireEvent.click(within(await thread()).getByRole("button", { name: "Sohbet ayrıntıları" }));
    return screen.findByRole("complementary", { name: "Ayrıntılar" });
  }

  it("ayrıntı paneli: sessize alma açılıp kapanır ve listede belli olur", async () => {
    api.muteConversation.mockResolvedValue(undefined);
    const panel = await openDetails();
    fireEvent.click(within(panel).getByRole("button", { name: "Sessize al" }));
    await waitFor(() => expect(api.muteConversation).toHaveBeenCalledWith(DIRECT_ID, true));
    const list = screen.getByRole("region", { name: "Mesajlar" });
    expect(await within(list).findByRole("img", { name: "Sessizde" })).toBeInTheDocument();

    fireEvent.click(within(panel).getByRole("button", { name: "Sesi aç" }));
    await waitFor(() => expect(api.muteConversation).toHaveBeenCalledWith(DIRECT_ID, false));

    fireEvent.click(within(panel).getByRole("button", { name: "Sohbete dön" }));
    expect(screen.queryByRole("complementary")).not.toBeInTheDocument();
  });

  it("sabitlenen mesaj sohbette kimin sabitlediğini söyleyen satırla görünür ve işlem onaylanır", async () => {
    openDirect();
    const later = { messageId: lastFromPeer.id, pinnedBy: PEER, pinnedAt: "2030-01-01T00:00:00Z" };
    api.pinMessage.mockResolvedValue(undefined);
    renderScreen();
    const row = await bubble("naber");
    api.pins.mockResolvedValue({ items: [lastFromPeer], marks: [later] });
    fireEvent.click(within(row).getByRole("button", { name: "Deniz mesajı için işlemler" }));
    fireEvent.click(await screen.findByRole("menuitem", { name: "Sabitle" }));

    const region = await thread();
    expect(await within(region).findByText("Mesaj sabitlendi")).toBeInTheDocument();
    fireEvent.click(await within(region).findByRole("button", { name: "Deniz bir mesaj sabitledi" }));
    expect(Element.prototype.scrollIntoView).toHaveBeenCalled();
  });

  it("sohbet penceresi: küçültünce sohbet bara alınır, kapatınca gelinen sayfaya dönülür", async () => {
    openDirect();
    sessionStorage.setItem("ltz.messages.return", "/tr/kutuphane");
    renderScreen();
    const region = await thread();
    await within(region).findByRole("link", { name: "Deniz" });
    fireEvent.click(within(region).getByRole("button", { name: "Sohbeti küçült" }));
    expect(JSON.parse(sessionStorage.getItem(`ltz.messages.dock.${ME}`)!)).toEqual([{ id: DIRECT_ID, title: "Deniz" }]);
    expect(push).toHaveBeenCalledWith("/tr/kutuphane", expect.anything());
    expect(screen.queryByRole("region", { name: "Deniz" })).not.toBeInTheDocument();

    // Sayfada yeniden açılan sohbet bardan kalkar; kapatınca bara alınmaz.
    fireEvent.click(screen.getByRole("button", { name: /^Deniz(?! sohbet)/ }));
    fireEvent.click(within(await thread()).getByRole("button", { name: "Sohbeti kapat" }));
    expect(JSON.parse(sessionStorage.getItem(`ltz.messages.dock.${ME}`)!)).toEqual([]);
    expect(push).toHaveBeenCalledTimes(2);
  });

  it("ayrıntı paneli: medya kategorilere ayrılır ve sayfa sayfa listelenir", async () => {
    const id = "66666666-6666-4666-8666-666666666666";
    const image = (seq: number) =>
      message({
        seq,
        type: "IMAGE",
        body: null,
        attachment: { id, url: `/api/v1/messaging/conversations/${DIRECT_ID}/attachments/${id}`, mimeType: "image/png", sizeBytes: 10, width: 10, height: 10, frameCount: 1, durationMs: null, waveform: null }
      });
    api.media.mockResolvedValueOnce({ items: [image(9)], hasMore: true }).mockResolvedValueOnce({ items: [image(4)], hasMore: false });
    const panel = await openDetails();
    expect(await within(panel).findAllByRole("button", { name: "Görseli büyüt" })).toHaveLength(1);
    fireEvent.click(within(panel).getByRole("button", { name: "Daha fazla" }));
    await waitFor(() => expect(within(panel).getAllByRole("button", { name: "Görseli büyüt" })).toHaveLength(2));
    expect(api.media).toHaveBeenLastCalledWith(DIRECT_ID, { type: "IMAGE", before: 9 });

    fireEvent.click(within(panel).getByRole("tab", { name: "Sesler" }));
    expect(await within(panel).findByText("Henüz sesli mesaj yok.")).toBeInTheDocument();
    expect(api.media).toHaveBeenLastCalledWith(DIRECT_ID, { type: "VOICE" }, expect.anything());
  });

  it("ayrıntı paneli: sohbette arar; eski sonuç için geçmiş yüklenip mesaja gidilir", async () => {
    const old = message({ seq: 1, body: "lobi kodu 4821" });
    api.history.mockReset();
    api.history.mockImplementation(async (_id: string, query: { before?: number }) =>
      query.before ? { items: [old], hasMore: false } : { items: [lastFromPeer], hasMore: true }
    );
    api.search.mockResolvedValue({ items: [old], hasMore: false });
    const panel = await openDetails();
    fireEvent.change(within(panel).getByRole("searchbox", { name: "Sohbette ara" }), { target: { value: "lobi" } });
    const result = await within(panel).findByRole("button", { name: /lobi kodu 4821/ });
    expect(api.search).toHaveBeenCalledWith(DIRECT_ID, { q: "lobi" }, expect.anything());

    fireEvent.click(result);
    await waitFor(() => expect(api.history).toHaveBeenCalledWith(DIRECT_ID, { before: 2, limit: 30 }));
    await waitFor(() => expect(Element.prototype.scrollIntoView).toHaveBeenCalled());
  });

  it("ayrıntı paneli: sohbet silme onay ister, sohbet listeden kalkar", async () => {
    api.clearConversation.mockResolvedValue(undefined);
    const panel = await openDetails();
    fireEvent.click(within(panel).getByRole("button", { name: "Sohbeti sil" }));
    expect(api.clearConversation).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Sohbet silinsin mi?" })).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(api.clearConversation).toHaveBeenCalledWith(DIRECT_ID));
    await waitFor(() => expect(screen.queryByRole("region", { name: "Deniz" })).not.toBeInTheDocument());
    const list = screen.getByRole("region", { name: "Mesajlar" });
    expect(within(list).queryByRole("button", { name: /^Deniz sohbetini/ })).not.toBeInTheDocument();
  });

  it("gelen sesli mesaj kendi oynatıcımızla çalınır; indirme sunan tarayıcı denetimi yoktur", async () => {
    openDirect();
    const id = "55555555-5555-4555-8555-555555555555";
    const spoken = message({
      seq: 3,
      type: "VOICE",
      body: null,
      attachment: { id, url: `/api/v1/messaging/conversations/${DIRECT_ID}/attachments/${id}`, mimeType: "audio/webm", sizeBytes: 10, width: null, height: null, frameCount: null, durationMs: 4000, waveform: null }
    });
    api.history.mockResolvedValue({ items: [spoken, lastFromPeer], hasMore: false });
    const play = vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue(undefined);
    renderScreen();
    const player = await within(await thread()).findByRole("group", { name: "Sesli mesaj, 4 saniye" });
    const audio = player.querySelector("audio")!;
    expect(audio).not.toHaveAttribute("controls");
    expect(player).toHaveTextContent("0:04");

    fireEvent.click(within(player).getByRole("button", { name: "Oynat" }));
    expect(play).toHaveBeenCalled();
    fireEvent.play(audio);
    expect(within(player).getByRole("button", { name: "Duraklat" })).toBeInTheDocument();
    play.mockRestore();
  });

  it("mikrofondan ses gelmediyse kayıt gönderilmez, neden gösterilir", async () => {
    openDirect();
    voice.supported = "audio/webm;codecs=opus";
    voice.stop.mockResolvedValue({ blob: new Blob(["x"]), waveform: [], durationMs: 3000, silent: true });
    renderScreen();
    await bubble("naber");
    fireEvent.click(screen.getByRole("button", { name: "Sesli mesaj kaydet" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sesli mesajı gönder" }));
    expect(await screen.findByText(/Mikrofondan ses gelmedi/)).toBeInTheDocument();
    expect(api.upload).not.toHaveBeenCalled();
  });

  it("mikrofon desteklenmiyorsa kayıt düğmesi çıkmaz", async () => {
    openDirect();
    renderScreen();
    await bubble("naber");
    expect(screen.queryByRole("button", { name: "Sesli mesaj kaydet" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Gönder" })).toBeDisabled();
  });

  it("?to= ile gelinince birebir sohbet açılır ve adres sohbete çevrilir; engelde neden gösterilir", async () => {
    search = new URLSearchParams({ to: PEER });
    api.openDirect.mockResolvedValueOnce(conversation());
    const { unmount } = renderScreen();
    await waitFor(() => expect(api.openDirect).toHaveBeenCalledWith(PEER));
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/tr/mesajlar"));
    expect(await thread()).toBeInTheDocument();
    unmount();
    sessionStorage.clear();

    search = new URLSearchParams({ to: OTHER });
    api.openDirect.mockRejectedValueOnce(new ApiHttpError(403, { code: "MESSAGING_NOT_ALLOWED" }));
    renderScreen();
    expect(await screen.findByText("Bu kişiyle mesajlaşamazsın.")).toBeInTheDocument();
  });

  it("grup sahibi adı değiştirir; başkasının değişikliği canlı olayla gelir", async () => {
    search = new URLSearchParams({ c: GROUP_ID });
    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı", myRole: "OWNER" }));
    api.history.mockResolvedValue({ items: [], hasMore: false });
    api.renameGroup.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Sabah Takımı", myRole: "OWNER" }));
    renderScreen();
    const region = await screen.findByRole("region", { name: "Gece Takımı" });
    fireEvent.click(within(region).getByRole("button", { name: "Sohbet ayrıntıları" }));

    fireEvent.click(await screen.findByRole("button", { name: "Grup adını değiştir" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Grup adı" }), { target: { value: "  Sabah Takımı " } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));

    await waitFor(() => expect(api.renameGroup).toHaveBeenCalledWith(GROUP_ID, "Sabah Takımı"));
    expect(await screen.findByRole("region", { name: "Sabah Takımı" })).toBeInTheDocument();

    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Öğlen Takımı", myRole: "OWNER" }));
    await act(async () => void stream?.onEvent({ type: "conversation", data: { conversationId: GROUP_ID } }));
    expect(await screen.findByRole("region", { name: "Öğlen Takımı" })).toBeInTheDocument();
  });

  it("üye ekleme penceresinde arkadaşlar listelenir, adla aranır ve tek tıkla eklenir", async () => {
    search = new URLSearchParams({ c: GROUP_ID });
    const group = conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı", myRole: "OWNER" });
    api.getConversation.mockResolvedValue(group);
    api.addMembers.mockResolvedValue({
      ...group,
      members: [...group.members, { userId: OTHER, role: "MEMBER", joinedAt: "2026-11-20T09:00:00.000Z" }]
    });
    renderScreen();
    const region = await screen.findByRole("region", { name: "Gece Takımı" });
    fireEvent.click(within(region).getByRole("button", { name: "Sohbet ayrıntıları" }));
    fireEvent.click(await screen.findByRole("button", { name: "Üye Ekle" }));

    const dialog = await screen.findByRole("dialog", { name: "Üye Ekle" });
    fireEvent.click(await within(dialog).findByRole("button", { name: "Ece kişisini gruba ekle" }));
    await waitFor(() => expect(api.addMembers).toHaveBeenCalledWith(GROUP_ID, [OTHER]));
    await waitFor(() => expect(within(dialog).getAllByText("Grupta")).toHaveLength(2));

    fireEvent.change(within(dialog).getByRole("searchbox"), { target: { value: "can" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Ara" }));
    expect(await within(dialog).findByRole("button", { name: "Can kişisini gruba ekle" })).toBeInTheDocument();
  });

  it("sıradan üye grup adını değiştiremez", async () => {
    search = new URLSearchParams({ c: GROUP_ID });
    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı", myRole: "MEMBER" }));
    renderScreen();
    const region = await screen.findByRole("region", { name: "Gece Takımı" });
    fireEvent.click(within(region).getByRole("button", { name: "Sohbet ayrıntıları" }));
    await screen.findByRole("button", { name: "Gruptan ayrıl" }).catch(() => undefined);
    expect(screen.queryByRole("button", { name: "Grup adını değiştir" })).not.toBeInTheDocument();
  });

  it("karşı taraf çevrimiçiyse ve yazıyorsa başlıkta görünür; mesaj gelince yazıyor kalkar", async () => {
    openDirect();
    api.presence.mockResolvedValue({ online: [PEER] });
    renderScreen();
    const region = await thread();
    expect(await within(region).findByText("Çevrimiçi")).toBeInTheDocument();

    act(() => stream?.onEvent({ type: "typing", data: { conversationId: DIRECT_ID, userId: PEER } }));
    expect(within(region).getByText("yazıyor…")).toBeInTheDocument();

    act(() => stream?.onEvent({ type: "message", data: message({ seq: 3, body: "geldim" }) }));
    expect(within(region).queryByText("yazıyor…")).not.toBeInTheDocument();
  });

  it("grupta yazanın adı ve çevrimiçi sayısı görünür", async () => {
    search = new URLSearchParams({ c: GROUP_ID });
    api.getConversation.mockResolvedValue(conversation({ id: GROUP_ID, type: "GROUP", title: "Gece Takımı" }));
    api.presence.mockResolvedValue({ online: [PEER, OTHER] });
    renderScreen();
    const region = await screen.findByRole("region", { name: "Gece Takımı" });
    expect(await within(region).findByText(/2 çevrimiçi/)).toBeInTheDocument();

    act(() => stream?.onEvent({ type: "typing", data: { conversationId: GROUP_ID, userId: PEER } }));
    expect(await within(region).findByText("Deniz yazıyor…")).toBeInTheDocument();
  });

  it("yazarken sinyal gönderilir ama her tuşta değil", async () => {
    openDirect();
    renderScreen();
    const box = within(await thread()).getByRole("textbox");
    fireEvent.change(box, { target: { value: "s" } });
    fireEvent.change(box, { target: { value: "se" } });
    fireEvent.change(box, { target: { value: "sel" } });

    expect(api.typing).toHaveBeenCalledTimes(1);
    expect(api.typing).toHaveBeenCalledWith(DIRECT_ID);
  });
});
