/** notification-service yanıtı (`docs/api.md` → `## NOTIFICATION`). */
export type NotificationRecord = {
  id: string;
  type: "MESSAGE";
  /** `MESSAGE` için sohbet kimliği. */
  subjectId: string;
  conversationType: "DIRECT" | "GROUP";
  actorId: string;
  /** Okunmadan biriken mesaj sayısı. */
  count: number;
  read: boolean;
  createdAt: string;
  updatedAt: string;
};

export type NotificationPage = { items: NotificationRecord[]; nextCursor?: string };
