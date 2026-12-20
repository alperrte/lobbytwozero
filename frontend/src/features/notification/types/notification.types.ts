/** notification-service yanıtı (`docs/api.md` → `## NOTIFICATION`). */
export type NotificationRecord = {
  id: string;
  type:
    | "MESSAGE"
    | "FRIEND_REQUEST"
    | "FRIEND_REQUEST_ACCEPTED"
    | EventNotificationType
    | CommunityNotificationType
    | NewsNotificationType
    | HardwareNotificationType;
  /**
   * `MESSAGE` için sohbet, arkadaşlık bildirimleri için karşı hesabın, etkinlik bildirimleri için etkinliğin, topluluk
   * bildirimleri için gönderinin, haber bildirimleri için haberin, donanım bildirimleri için ürünün (inceleme) ya da
   * kampanya gönderisinin kimliği.
   */
  subjectId: string;
  /** Yalnız `MESSAGE` bildirimlerinde doludur. */
  conversationType?: "DIRECT" | "GROUP";
  /** Son işlemi yapan hesap; `POST_DOWNVOTED` bildiriminde gizlidir (`null`). */
  actorId: string | null;
  /** Okunmadan biriken olay sayısı (mesaj, oy, yorum). */
  count: number;
  read: boolean;
  createdAt: string;
  updatedAt: string;
  /** Yalnız etkinlik bildirimlerinde doludur. */
  event?: NotificationEventDetails;
  /** Yalnız topluluk bildirimlerinde doludur. */
  community?: NotificationCommunityDetails;
  /** Yalnız donanım moderasyon bildirimlerinde doludur. */
  hardware?: NotificationHardwareDetails;
  /** Yalnız haber bildirimlerinde doludur. */
  news?: NotificationNewsDetails;
};

/** Haber bildirimleri (content-service): habere yukarı oy ve yorum. Aşağı oy bildirilmez. */
export type NewsNotificationType = "NEWS_UPVOTED" | "NEWS_COMMENTED";

/** Bildirimin hedefi; `commentId` ve `reply` yalnız yorum bildiriminde gelir. */
export type NotificationNewsDetails = {
  contentId: string;
  commentId?: string;
  /** Alıcının haberdeki kendi yorumuna yanıt geldi. */
  reply?: boolean;
};

/** Donanım moderasyon bildirimleri (hardware-service, HW-13/HW-14): içerik yönetici kararıyla kaldırıldı. */
export type HardwareNotificationType = "HARDWARE_REVIEW_REMOVED" | "DEAL_POST_REMOVED";

/** Alan yalnız ilgili türde gelir; raporlayan ya da karar veren kimliği taşınmaz. */
export type NotificationHardwareDetails = { productName?: string; dealTitle?: string };

/** Topluluk bildirimleri (community-service, COM-18): gönderiye yukarı oy, aşağı oy ve yorum. */
export type CommunityNotificationType = "POST_UPVOTED" | "POST_DOWNVOTED" | "POST_COMMENTED";

/** Bildirimin hedefi; `commentId` ve `reply` yalnız yorum bildiriminde gelir (en son yorum). */
export type NotificationCommunityDetails = {
  postId: string;
  commentId?: string;
  /** Alıcının kendi yorumuna yanıt geldi. */
  reply?: boolean;
};

/** Etkinlik bildirimleri (event-service, NOT-EVT-01/02/03). */
export type EventNotificationType = "EVENT_REMINDER" | "EVENT_CANCELLED" | "EVENT_UPDATED";

/** Olay anındaki etkinlik bilgisi; alan yalnız ilgili türde gelir. */
export type NotificationEventDetails = {
  title: string;
  startsAt?: string;
  endsAt?: string;
  /** Yalnız hatırlatmada: teslim anına göre kalan dakika (1–180). */
  minutesUntilStart?: number;
  /** Yalnız güncellemede: başlangıç ya da bitiş değişti mi. */
  scheduleChanged?: boolean;
};

export type NotificationPage = { items: NotificationRecord[]; nextCursor?: string };
