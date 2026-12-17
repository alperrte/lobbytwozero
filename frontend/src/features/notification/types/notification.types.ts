/** notification-service kullanıcı uçlarının sözleşmesi (docs/api.md NOTIFICATION). */
export type NotificationTarget = { type: string; id: string };

export type NotificationItem = {
  id: string;
  /** Bilinen türler: EVENT_REMINDER, EVENT_CANCELLED, EVENT_UPDATED. Bilinmeyen tür menüde gösterilmez. */
  type: string;
  params: Record<string, unknown>;
  target: NotificationTarget | null;
  read: boolean;
  createdAt: string;
};

export type NotificationPage = { items: NotificationItem[]; nextCursor: string | null };
