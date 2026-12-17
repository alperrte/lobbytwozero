"use client";

import { createContext } from "react";

/**
 * Kabuğun (navbar zili) bildirim sınırı. Kabuk `features/*` import edemez; `features/notification`
 * NotificationProvider bu bağlamı doldurur, kabuk `useShellNotifications()` ile okur. Sağlayıcı yoksa liste boştur.
 */
export type ShellNotification = {
  id: string;
  title: string;
  body?: string;
  read: boolean;
  /** Bildirim zamanı (kısa, kullanıcının dilinde); `body` zaman dışında bir metin taşıdığında doludur. */
  time?: string;
};

export type ShellNotifications = {
  items: readonly ShellNotification[];
  /** Bildirime tıklandı: okundu yapılır ve ilgili yere gidilir. */
  select?: (id: string) => void;
  readAll?: () => void;
  /** Zil açıldı: tarayıcı bildirimi izni yalnız bir kullanıcı hareketiyle istenebilir. */
  opened?: () => void;
};

export const ShellNotificationsContext = createContext<ShellNotifications>({ items: [] });
