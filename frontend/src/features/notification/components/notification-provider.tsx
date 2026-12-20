"use client";

import { useCallback, useEffect, useMemo, useRef, useState, useSyncExternalStore, type ReactNode } from "react";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import { fetchProfileCards } from "@/features/social";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { isViewingConversation, subscribeViewing, viewingVersion } from "@/shared/lib/notifications/viewing";
import { ShellNotificationsContext, type ShellNotifications } from "@/shared/providers/shell-notifications-context";
import { askPermission, claimAlert, playChime, showBrowserNotification } from "../services/alerts";
import { notificationApi } from "../services/notification-api";
import {
  communityTarget,
  hardwareTarget,
  isCommunityNotification,
  isEventNotification,
  isHardwareNotification,
  isNewsNotification,
  newsTarget,
  presentEventNotification,
  presentHardwareNotification,
  type EventNotificationTexts,
  type HardwareNotificationTexts
} from "../services/notification-presenter";
import type { NotificationRecord } from "../types/notification.types";

/** Yeni bildirim en geç bu sürede görünür (FR-NOT: gerçek zamana yakın). */
const POLL_MS = 15_000;
const EMPTY: readonly NotificationRecord[] = [];

type Loaded = { owner: string; items: readonly NotificationRecord[] };

const ignore = () => undefined;

/** Etkinlik bildirimi ve aktörü gizli (aşağı oy) bildirim kişi adı göstermez; diğerleri için ad çekilir. */
const needsName = (item: NotificationRecord): item is NotificationRecord & { actorId: string } =>
  !isEventNotification(item) && item.actorId !== null;

const onScreen = (item: NotificationRecord) =>
  document.visibilityState === "visible" && isViewingConversation(item.subjectId);

/** Oturum açıkken bildirimleri çeker ve navbar ziline verir. Misafirde istek atılmaz. */
export function NotificationProvider({ children }: Readonly<{ children: ReactNode }>) {
  const session = useSession();
  const meId = session.status === "authenticated" ? session.me.accountId : null;
  const t = useTranslations("Notifications");
  const tEvent = useTranslations("Notification");
  const locale = useLocale();
  const format = useFormatter();
  const router = useRouter();
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [names, setNames] = useState<ReadonlyMap<string, string>>(new Map());
  const items = loaded && loaded.owner === meId ? loaded.items : EMPTY;
  const viewing = useSyncExternalStore(subscribeViewing, viewingVersion, viewingVersion);

  const markLocally = useCallback((matches: (item: NotificationRecord) => boolean) => {
    setLoaded((current) =>
      current && { ...current, items: current.items.map((item) => (matches(item) ? { ...item, read: true } : item)) }
    );
  }, []);

  useEffect(() => {
    if (!meId) return;
    let active = true;
    const refresh = () => {
      notificationApi.list().then((page) => {
        if (active) setLoaded({ owner: meId, items: page.items ?? [] });
      }, ignore); // Servis yanıt vermezse son liste kalır; sonraki turda yeniden denenir.
    };
    refresh();
    const timer = setInterval(refresh, POLL_MS);
    const onVisible = () => {
      if (document.visibilityState === "visible") refresh();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      active = false;
      clearInterval(timer);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [meId]);

  // Ekranda açık sohbetin bildirimi okunmuş sayılır.
  useEffect(() => {
    if (document.visibilityState !== "visible") return;
    const seen = new Set(
      items.filter((item) => !item.read && isViewingConversation(item.subjectId)).map((item) => item.subjectId)
    );
    for (const subjectId of seen) {
      notificationApi.markAllRead(subjectId).then(() => markLocally((item) => item.subjectId === subjectId), ignore);
    }
  }, [items, viewing, markLocally]);

  useEffect(() => {
    const missing = [...new Set(items.filter(needsName).map((item) => item.actorId))].filter((id) => !names.has(id));
    if (missing.length === 0) return;
    let active = true;
    const remember = (name: (id: string) => string) => {
      if (!active) return;
      setNames((current) => {
        const next = new Map(current);
        for (const id of missing) next.set(id, name(id));
        return next;
      });
    };
    fetchProfileCards(missing).then(
      (cards) => remember((id) => cards.get(id)?.displayName ?? cards.get(id)?.username ?? ""),
      () => remember(() => "") // Ad alınamazsa yedek metin kullanılır; uyarı kaybolmaz.
    );
    return () => {
      active = false;
    };
  }, [items, names]);

  const eventTexts = useMemo<EventNotificationTexts>(
    () => ({
      reminderTitle: () => tEvent("eventReminder.title"),
      reminderBody: (title, remaining) => tEvent("eventReminder.body", { title, remaining }),
      cancelledTitle: () => tEvent("eventCancelled.title"),
      cancelledBody: (title) => tEvent("eventCancelled.body", { title }),
      updatedTitle: () => tEvent("eventUpdated.title"),
      updatedBody: (title) => tEvent("eventUpdated.body", { title }),
      updatedSchedule: (start) => tEvent("eventUpdated.schedule", { start }),
      hours: (count) => tEvent("duration.hours", { count }),
      minutes: (count) => tEvent("duration.minutes", { count }),
      dateTime: (iso) =>
        new Intl.DateTimeFormat(locale, { dateStyle: "medium", timeStyle: "short" }).format(new Date(iso))
    }),
    [tEvent, locale]
  );

  const hardwareTexts = useMemo<HardwareNotificationTexts>(
    () => ({
      reviewRemovedTitle: () => tEvent("hardwareReviewRemoved.title"),
      reviewRemovedBody: (productName) => tEvent("hardwareReviewRemoved.body", { productName }),
      dealRemovedTitle: () => tEvent("dealPostRemoved.title"),
      dealRemovedBody: (dealTitle) => tEvent("dealPostRemoved.body", { dealTitle })
    }),
    [tEvent]
  );

  /** Metni kişi adından değil kaydın kendi alanlarından kurulan bildirim (etkinlik, donanım). */
  const detailOf = useCallback(
    (item: NotificationRecord) =>
      presentEventNotification(item, eventTexts) ?? presentHardwareNotification(item, hardwareTexts),
    [eventTexts, hardwareTexts]
  );

  const titleOf = useCallback(
    (item: NotificationRecord) => {
      const detail = detailOf(item);
      if (detail) return detail.title;
      const values = { name: (item.actorId && names.get(item.actorId)) || t("someone"), count: item.count };
      if (item.type === "POST_UPVOTED") return t("postUpvoted", { ...values, others: Math.max(0, item.count - 1) });
      if (item.type === "POST_DOWNVOTED") return t("postDownvoted", { count: item.count });
      if (item.type === "POST_COMMENTED") return t(item.community?.reply ? "commentReplied" : "postCommented", values);
      if (item.type === "NEWS_UPVOTED") return t("newsUpvoted", { ...values, others: Math.max(0, item.count - 1) });
      if (item.type === "NEWS_COMMENTED") return t(item.news?.reply ? "newsCommentReplied" : "newsCommented", values);
      if (item.type === "FRIEND_REQUEST") return t("friendRequest", values);
      if (item.type === "FRIEND_REQUEST_ACCEPTED") return t("friendRequestAccepted", values);
      return t(item.conversationType === "GROUP" ? "groupMessage" : "directMessage", values);
    },
    [names, t, detailOf]
  );

  /** Bildirimin ait olduğu sayfayı açar. */
  const openTarget = useCallback(
    (item: NotificationRecord) => {
      if (isEventNotification(item)) router.push({ pathname: "/events/[eventId]", params: { eventId: item.subjectId } });
      else if (isCommunityNotification(item)) router.push(communityTarget(item));
      else if (isHardwareNotification(item)) router.push(hardwareTarget(item));
      else if (isNewsNotification(item)) router.push(newsTarget(item));
      else if (item.type === "FRIEND_REQUEST") router.push("/friends/requests");
      else if (item.type === "FRIEND_REQUEST_ACCEPTED") router.push("/friends");
      else router.push({ pathname: "/messages", query: { c: item.subjectId } });
    },
    [router]
  );

  // Uyarı yalnız sonradan gelen bildirim içindir: ilk yüklemedeki okunmamışlar ses çıkarmaz.
  const alerted = useRef<{ owner: string; counts: Map<string, number> } | null>(null);
  useEffect(() => {
    if (!loaded || loaded.owner !== meId || loaded.items.some((item) => needsName(item) && !names.has(item.actorId))) {
      return;
    }
    const previous = alerted.current?.owner === meId ? alerted.current.counts : null;
    alerted.current = { owner: meId, counts: new Map(loaded.items.map((item) => [item.id, item.count])) };
    if (!previous) return;
    const fresh = loaded.items.filter(
      (item) =>
        !item.read &&
        item.count > (previous.get(item.id) ?? 0) &&
        !onScreen(item) &&
        claimAlert(`${item.id}:${item.count}`)
    );
    if (fresh.length === 0) return;
    playChime();
    for (const item of fresh) showBrowserNotification(titleOf(item), () => openTarget(item));
  }, [loaded, meId, names, titleOf, openTarget]);

  const value = useMemo<ShellNotifications>(() => {
    const now = new Date();
    return {
      items: items.flatMap((item) => {
        const time = format.relativeTime(new Date(item.updatedAt), now);
        if (!isEventNotification(item) && !isHardwareNotification(item)) {
          return [{ id: item.id, title: titleOf(item), body: time, read: item.read }];
        }
        // Etkinlik ve donanım bildiriminde metin içeriği anlatır; zaman ayrı satırda gösterilir.
        const detail = detailOf(item);
        return detail ? [{ id: item.id, title: detail.title, body: detail.body, time, read: item.read }] : [];
      }),
      select: (id) => {
        const chosen = items.find((item) => item.id === id);
        if (!chosen) return;
        if (!chosen.read) {
          markLocally((item) => item.id === id);
          notificationApi.markRead(id).catch(ignore);
        }
        openTarget(chosen);
      },
      opened: askPermission,
      readAll: () => {
        markLocally(() => true);
        notificationApi.markAllRead().catch(ignore);
      }
    };
  }, [items, titleOf, openTarget, format, markLocally, detailOf]);

  return <ShellNotificationsContext.Provider value={value}>{children}</ShellNotificationsContext.Provider>;
}
