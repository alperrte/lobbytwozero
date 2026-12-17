/** notification-service yanıtı (`docs/api.md` → `## NOTIFICATION`). */
export type NotificationRecord = {
  id: string;
  type: "MESSAGE" | "FRIEND_REQUEST" | "FRIEND_REQUEST_ACCEPTED" | EventNotificationType;
  /** `MESSAGE` için sohbet, arkadaşlık bildirimleri için karşı hesabın, etkinlik bildirimleri için etkinliğin kimliği. */
  subjectId: string;
  /** Yalnız `MESSAGE` bildirimlerinde doludur. */
  conversationType?: "DIRECT" | "GROUP";
  actorId: string;
  /** Okunmadan biriken mesaj sayısı. */
  count: number;
  read: boolean;
  createdAt: string;
  updatedAt: string;
  /** Yalnız etkinlik bildirimlerinde doludur. */
  event?: NotificationEventDetails;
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
