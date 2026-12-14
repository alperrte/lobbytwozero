/**
 * Social Service tipleri.
 *
 * İki ayrı grup vardır:
 * 1. **API sözleşmesi** (`Friend`, `FriendRequest`, `Block`, `InviteCode`, `CursorPage`): social-service yanıtlarıyla birebir
 *    aynıdır (`docs/api.md` SOCIAL). Kimlikler UUID, zamanlar ISO-8601 (UTC) metindir.
 * 2. **Görünüm zenginleştirmesi** (`SocialProfile`): social-service bu bilgileri TUTMAZ.
 *    Ad, kullanıcı adı ve avatar user-service toplu profil kartından (`POST /api/v1/user/profiles/batch`) gelir.
 */

export type UserId = string;

/** `GET /api/v1/social/*` liste uçlarının ortak imleçli sayfa biçimi. `nextCursor` null ise son sayfadır. */
export type CursorPage<T> = {
  items: T[];
  nextCursor: string | null;
};

export type Friend = {
  friendId: UserId;
  since: string;
};

export type FriendRequestStatus = "PENDING" | "ACCEPTED" | "REJECTED" | "CANCELLED";

export type FriendRequest = {
  id: string;
  senderId: UserId;
  receiverId: UserId;
  status: FriendRequestStatus;
  createdAt: string;
  respondedAt: string | null;
};

export type Block = {
  blockedUserId: UserId;
  createdAt: string;
};

export type InviteCode = {
  code: string;
  createdAt: string;
  expiresAt: string;
  maxUses: number;
  usedCount: number;
};

export type PageQuery = {
  limit?: number;
  cursor?: string | null;
};

/* ---------- Görünüm zenginleştirmesi (social-service dışı) ---------- */

export type SocialProfile = {
  userId: UserId;
  /**
   * Görünen ad. `null`: user-service kartı vermedi (hesap silinmiş/yasaklı ya da aranızda engel var; user-service bunları
   * sessizce atlar) veya kullanıcı ad belirlememiş. Arayüz bu durumda yedek ad gösterir.
   */
  displayName: string | null;
  username: string | null;
  /** Gateway'e göre göreli küçük avatar yolu (`/api/v1/user/media/...`); yoksa `null`. */
  avatarPath: string | null;
  /** Avatar fotoğrafı yoksa çizilecek simgenin tohumu. */
  avatarSeed: string;
};

export type RelationshipStatus = "SELF" | "FRIEND" | "REQUEST_SENT" | "REQUEST_RECEIVED" | "BLOCKED" | "NONE";

/** Token sahibinin bir hesapla ilişkisi; `requestId` yalnız bekleyen istek varsa dolu. */
export type Relationship = {
  userId: UserId;
  status: RelationshipStatus;
  requestId: string | null;
};

/** Kart ve satırların gösterdiği görünüm: kimlik + profil. */
export type SocialPerson = {
  profile: SocialProfile;
};

export type FriendView = SocialPerson & { friend: Friend };
export type FriendRequestView = SocialPerson & { request: FriendRequest };
export type BlockView = SocialPerson & { block: Block };

/** Sekme rozeti: `more` doğruysa gerçek sayı `count`'tan büyüktür ("50+" gösterilir). Serviste sayım ucu yoktur. */
export type SocialCount = { count: number; more: boolean };

export type SocialCounts = {
  friends: SocialCount;
  incoming: SocialCount;
  outgoing: SocialCount;
  blocked: SocialCount;
};
