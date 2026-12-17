"use client";

import { useContext } from "react";
import { ShellNotificationsContext, type ShellNotifications } from "@/shared/providers/shell-notifications-context";

export type { ShellNotification, ShellNotifications } from "@/shared/providers/shell-notifications-context";

/** Kabuğun bildirimleri. Bağlam `shared/providers/shell-notifications-context` içindedir; sahte kayıt üretilmez. */
export function useShellNotifications(): ShellNotifications {
  return useContext(ShellNotificationsContext);
}
