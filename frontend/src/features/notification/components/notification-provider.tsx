"use client";

import { useMemo, type ReactNode } from "react";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import {
  ShellNotificationsContext,
  type ShellNotification,
  type ShellNotifications
} from "@/shared/providers/shell-notifications-context";
import { useNotifications } from "../hooks/use-notifications";
import type { NotificationApi } from "../services/notification-api";
import { presentNotification, type NotificationTexts } from "../services/notification-presenter";

type NotificationProviderProps = {
  children: ReactNode;
  /** Test için sahte API adaptörü. */
  api?: NotificationApi;
};

/**
 * Kabuğun bildirim menüsünü gerçek notification-service verisiyle doldurur. `SessionProvider` içinde kullanılır: oturum
 * yoksa menü "giriş yap" boş durumunu gösterir, istek atılmaz.
 */
export function NotificationProvider({ children, api }: NotificationProviderProps) {
  const session = useSession();
  const accountId = session.status === "authenticated" ? session.me.accountId : null;
  const { state, loadFirstPage, loadMore, markRead, markAllRead } = useNotifications(accountId, api);
  const t = useTranslations("Notification");
  const format = useFormatter();
  const locale = useLocale();

  const loadedAt = state?.loadedAt ?? 0;
  const items = state?.items;
  const presented = useMemo(() => {
    const texts: NotificationTexts = {
      reminderTitle: () => t("eventReminder.title"),
      reminderBody: (title, remaining) => t("eventReminder.body", { title, remaining }),
      cancelledTitle: () => t("eventCancelled.title"),
      cancelledBody: (title) => t("eventCancelled.body", { title }),
      updatedTitle: () => t("eventUpdated.title"),
      updatedBody: (title) => t("eventUpdated.body", { title }),
      updatedSchedule: (start) => t("eventUpdated.schedule", { start }),
      hours: (count) => t("duration.hours", { count }),
      minutes: (count) => t("duration.minutes", { count }),
      dateTime: (iso) =>
        new Intl.DateTimeFormat(locale, { dateStyle: "medium", timeStyle: "short" }).format(new Date(iso)),
      relativeTime: (iso) => format.relativeTime(new Date(iso), loadedAt)
    };
    return (items ?? [])
      .map((item) => presentNotification(item, texts))
      .filter((item): item is ShellNotification => item !== null);
  }, [format, items, loadedAt, locale, t]);

  const value: ShellNotifications = {
    items: presented,
    unreadCount: state?.unreadCount ?? 0,
    status: state === null ? (session.status === "loading" ? "idle" : "signedOut") : state.status,
    hasMore: Boolean(state?.nextCursor),
    loadingMore: state?.loadingMore ?? false,
    onOpen: loadFirstPage,
    loadMore,
    markRead,
    markAllRead,
    retry: loadFirstPage
  };

  return <ShellNotificationsContext.Provider value={value}>{children}</ShellNotificationsContext.Provider>;
}
