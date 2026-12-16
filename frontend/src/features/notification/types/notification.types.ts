/** notification-service yanıtı (`docs/api.md` → `## NOTIFICATION`). */
export type NotificationRecord = {
  id: string;
  type: "MESSAGE" | "FRIEND_REQUEST" | "FRIEND_REQUEST_ACCEPTED";
  /** `MESSAGE` için sohbet, arkadaşlık bildirimleri için karşı hesabın kimliği. */
  subjectId: string;
  /** Yalnız `MESSAGE` bildirimlerinde doludur. */
  conversationType?: "DIRECT" | "GROUP";
  actorId: string;
  /** Okunmadan biriken mesaj sayısı. */
  count: number;
  read: boolean;
  createdAt: string;
  updatedAt: string;
};

export type NotificationPage = { items: NotificationRecord[]; nextCursor?: string };
