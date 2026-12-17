"use client";

import { createContext, type ComponentProps } from "react";
import type { Link } from "@/shared/lib/i18n/navigation";

/**
 * Kabuğun (navbar bildirim menüsü) bildirim sınırı. Kabuk `features/*` içeriğini import edemez; bildirim katmanı
 * (`features/notification` NotificationProvider) bu bağlamı gerçek API verisiyle doldurur. Sağlayıcı yoksa (testler,
 * oturum katmanı olmayan sayfalar) liste boş, sayaç sıfırdır; sahte bildirim veya sayaç üretilmez.
 */
export type ShellNotification = {
  id: string;
  title: string;
  body?: string;
  read: boolean;
  /** Bildirim zamanı, kullanıcının dilinde biçimlendirilmiş kısa metin. */
  time?: string;
  /** Tıklanınca açılacak sayfa (ör. etkinlik detayı). */
  href?: ComponentProps<typeof Link>["href"];
};

export type ShellNotificationStatus = "signedOut" | "idle" | "loading" | "ready" | "error";

export type ShellNotifications = {
  items: readonly ShellNotification[];
  /** Okunmamış sayısı (sunucuda 100'de kesilir). */
  unreadCount: number;
  status: ShellNotificationStatus;
  hasMore: boolean;
  loadingMore: boolean;
  /** Panel açıldı: liste ve sayaç tazelenir. */
  onOpen: () => void;
  loadMore: () => void;
  markRead: (id: string) => void;
  markAllRead: () => void;
  retry: () => void;
};

const noop = () => undefined;

export const EMPTY_SHELL_NOTIFICATIONS: ShellNotifications = {
  items: [],
  unreadCount: 0,
  status: "signedOut",
  hasMore: false,
  loadingMore: false,
  onOpen: noop,
  loadMore: noop,
  markRead: noop,
  markAllRead: noop,
  retry: noop
};

export const ShellNotificationsContext = createContext<ShellNotifications>(EMPTY_SHELL_NOTIFICATIONS);
