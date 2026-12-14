import type {
  Attachment,
  Conversation,
  ConversationId,
  ConversationPage,
  DeleteScope,
  GifPage,
  MemberRole,
  MediaKind,
  Message,
  MessageId,
  MessagePage,
  MessageReactions,
  MessageReads,
  PinMark,
  ReactionSummary,
  ReadMarker,
  SendMessageInput,
  UserId
} from "../types/messaging.types";
import { messagingRequest, uploadRequest } from "./messaging-http";

/**
 * messaging-service istemcisi (`docs/api.md` → `## MESSAGING`). Tüm yollar Gateway'in `/api/v1/messaging/**` önekindedir.
 * Kimlik yalnız oturum çerezinden (Gateway → Bearer) gelir; gövdeye gönderen kimliği yazılmaz (sunucu tanımsız alanı `400`
 * ile reddeder). Path parametreleri `encodeURIComponent` ile kaçırılır.
 */
const BASE = "/api/v1/messaging";

const id = (value: string) => encodeURIComponent(value);

function withQuery(path: string, query: Record<string, string | number | undefined>): `/${string}` {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== "") {
      params.set(key, String(value));
    }
  }
  const search = params.toString();
  return `${BASE}${path}${search ? `?${search}` : ""}` as `/${string}`;
}

const conversation = (conversationId: ConversationId) => `/conversations/${id(conversationId)}`;
const message = (conversationId: ConversationId, messageId: MessageId) =>
  `${conversation(conversationId)}/messages/${id(messageId)}`;

export type HistoryQuery = { before?: number; after?: number; limit?: number };

export const messagingApi = {
  listConversations(query: { limit?: number; cursor?: string | null } = {}, signal?: AbortSignal) {
    return messagingRequest<ConversationPage>(
      withQuery("/conversations", { limit: query.limit, cursor: query.cursor ?? undefined }),
      { signal }
    );
  },

  /** Tüm sohbetlerdeki okunmamış toplamı; `100` "100 ya da daha fazla" demektir. */
  unreadTotal(signal?: AbortSignal) {
    return messagingRequest<{ unreadCount: number }>(`${BASE}/unread-count`, { signal });
  },

  getConversation(conversationId: ConversationId, signal?: AbortSignal) {
    return messagingRequest<Conversation>(`${BASE}${conversation(conversationId)}`, { signal });
  },

  /** Varsa mevcut sohbet (200), yoksa yenisi (201) döner. */
  openDirect(userId: UserId) {
    return messagingRequest<Conversation>(`${BASE}/conversations/direct`, { method: "POST", body: { userId } });
  },

  createGroup(title: string, memberIds: UserId[]) {
    return messagingRequest<Conversation>(`${BASE}/conversations/groups`, {
      method: "POST",
      body: { title, memberIds }
    });
  },

  addMembers(conversationId: ConversationId, userIds: UserId[]) {
    return messagingRequest<Conversation>(`${BASE}${conversation(conversationId)}/members`, {
      method: "POST",
      body: { userIds }
    });
  },

  removeMember(conversationId: ConversationId, userId: UserId) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}/members/${id(userId)}`, { method: "DELETE" });
  },

  /** Sohbetin şu an çevrimiçi olan diğer üyeleri (engel varsa boş). */
  presence(conversationId: ConversationId) {
    return messagingRequest<{ online: UserId[] }>(`${BASE}${conversation(conversationId)}/presence`);
  },

  /** "Yazıyor" sinyali; metin gönderilmez. */
  typing(conversationId: ConversationId) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}/typing`, { method: "POST" });
  },

  /** Grup adını değiştirir (sahip ya da yönetici). */
  renameGroup(conversationId: ConversationId, title: string) {
    return messagingRequest<Conversation>(`${BASE}${conversation(conversationId)}/title`, {
      method: "PUT",
      body: { title }
    });
  },

  changeRole(conversationId: ConversationId, userId: UserId, role: Exclude<MemberRole, "OWNER">) {
    return messagingRequest<Conversation>(`${BASE}${conversation(conversationId)}/members/${id(userId)}/role`, {
      method: "PUT",
      body: { role }
    });
  },

  leave(conversationId: ConversationId) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}/leave`, { method: "POST" });
  },

  pinConversation(conversationId: ConversationId, pinned: boolean) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}/pin`, { method: pinned ? "PUT" : "DELETE" });
  },

  muteConversation(conversationId: ConversationId, muted: boolean) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}/mute`, { method: muted ? "PUT" : "DELETE" });
  },

  /** Sohbeti yalnız kendi görünümünden siler; yeni mesaj gelince boş geçmişle geri döner. */
  clearConversation(conversationId: ConversationId) {
    return messagingRequest<void>(`${BASE}${conversation(conversationId)}`, { method: "DELETE" });
  },

  /** Görsel, GIF ve sesli mesajlar, yeniden eskiye. */
  media(conversationId: ConversationId, query: { type?: MediaKind; before?: number } = {}, signal?: AbortSignal) {
    return messagingRequest<MessagePage>(withQuery(`${conversation(conversationId)}/media`, query), { signal });
  },

  search(conversationId: ConversationId, query: { q: string; before?: number }, signal?: AbortSignal) {
    return messagingRequest<MessagePage>(withQuery(`${conversation(conversationId)}/search`, query), { signal });
  },

  pins(conversationId: ConversationId, signal?: AbortSignal) {
    return messagingRequest<{ items: Message[]; marks?: PinMark[] }>(`${BASE}${conversation(conversationId)}/pins`, { signal });
  },

  pinMessage(conversationId: ConversationId, messageId: MessageId, pinned: boolean) {
    return messagingRequest<void>(`${BASE}${message(conversationId, messageId)}/pin`, { method: pinned ? "PUT" : "DELETE" });
  },

  history(conversationId: ConversationId, query: HistoryQuery = {}, signal?: AbortSignal) {
    return messagingRequest<MessagePage>(withQuery(`${conversation(conversationId)}/messages`, query), { signal });
  },

  send(conversationId: ConversationId, input: SendMessageInput) {
    return messagingRequest<Message>(`${BASE}${conversation(conversationId)}/messages`, { method: "POST", body: input });
  },

  markRead(conversationId: ConversationId, seq: number) {
    return messagingRequest<ReadMarker>(`${BASE}${conversation(conversationId)}/read`, { method: "POST", body: { seq } });
  },

  reads(conversationId: ConversationId, messageId: MessageId, signal?: AbortSignal) {
    return messagingRequest<MessageReads>(`${BASE}${message(conversationId, messageId)}/reads`, { signal });
  },

  reactions(conversationId: ConversationId, messageId: MessageId, signal?: AbortSignal) {
    return messagingRequest<MessageReactions>(`${BASE}${message(conversationId, messageId)}/reactions`, { signal });
  },

  react(conversationId: ConversationId, messageId: MessageId, emoji: string) {
    return messagingRequest<ReactionSummary>(`${BASE}${message(conversationId, messageId)}/reaction`, {
      method: "PUT",
      body: { emoji }
    });
  },

  unreact(conversationId: ConversationId, messageId: MessageId) {
    return messagingRequest<void>(`${BASE}${message(conversationId, messageId)}/reaction`, { method: "DELETE" });
  },

  remove(conversationId: ConversationId, messageId: MessageId, scope: DeleteScope) {
    return messagingRequest<void>(withQuery(message(conversationId, messageId), { scope }), { method: "DELETE" });
  },

  forward(conversationId: ConversationId, messageId: MessageId, clientMessageId: string, targetConversationIds: ConversationId[]) {
    return messagingRequest<{ messages: Message[] }>(`${BASE}${message(conversationId, messageId)}/forward`, {
      method: "POST",
      body: { clientMessageId, targetConversationIds }
    });
  },

  /** `waveform` yalnız sesli mesajda verilir (64 adet 0–100). */
  upload(conversationId: ConversationId, file: Blob, onProgress: (fraction: number) => void, waveform?: number[]) {
    const path = withQuery(`${conversation(conversationId)}/attachments`, { waveform: waveform?.join(",") });
    return uploadRequest<Attachment>(path, file, onProgress);
  },

  gifTrending(query: { limit?: number; offset?: number } = {}, signal?: AbortSignal) {
    return messagingRequest<GifPage>(withQuery("/gifs/trending", query), { signal });
  },

  gifSearch(query: { q: string; limit?: number; offset?: number; lang?: "tr" | "en" }, signal?: AbortSignal) {
    return messagingRequest<GifPage>(withQuery("/gifs/search", query), { signal });
  }
};

export type MessagingSource = typeof messagingApi;
