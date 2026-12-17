"use client";

import { useContext } from "react";
import {
  ShellNotificationsContext,
  type ShellNotification,
  type ShellNotifications
} from "@/shared/providers/shell-notifications-context";

export type { ShellNotification, ShellNotifications };

/**
 * Kabuğun bildirim durumu. Bağlam `shared/providers/shell-notifications-context` içindedir ve `features/notification`
 * tarafından gerçek API verisiyle doldurulur; sağlayıcı yoksa boş durum döner.
 */
export function useShellNotifications(): ShellNotifications {
  return useContext(ShellNotificationsContext);
}
