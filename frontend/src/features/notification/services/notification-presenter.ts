import type { ShellNotification } from "@/shared/providers/shell-notifications-context";
import type { NotificationItem } from "../types/notification.types";

/**
 * Bildirim kaydını menü satırına çevirir. Metin sunucudan gelmez: tür bir çeviri anahtarına, `params` şablon
 * değişkenlerine karşılık gelir. Etkinlik adı kullanıcı içeriğidir ve yalnız düz metin olarak yerleştirilir.
 * Bilinmeyen tür ya da eksik parametreli kayıt gösterilmez (`null`).
 */
export type NotificationTexts = {
  reminderTitle: () => string;
  reminderBody: (title: string, remaining: string) => string;
  cancelledTitle: () => string;
  cancelledBody: (title: string) => string;
  updatedTitle: () => string;
  updatedBody: (title: string) => string;
  updatedSchedule: (start: string) => string;
  hours: (count: number) => string;
  minutes: (count: number) => string;
  dateTime: (iso: string) => string;
  relativeTime: (iso: string) => string;
};

/** Kalan süre: 3 saat ve üstü "3 saat"; altında saat ve dakika ("1 saat 20 dakika", "45 dakika"). */
export function remainingText(minutesUntilStart: number, texts: Pick<NotificationTexts, "hours" | "minutes">): string {
  const total = Math.min(180, Math.max(1, Math.round(minutesUntilStart)));
  const hours = Math.floor(total / 60);
  const minutes = total % 60;
  if (hours === 0) return texts.minutes(minutes);
  return minutes === 0 ? texts.hours(hours) : `${texts.hours(hours)} ${texts.minutes(minutes)}`;
}

const EVENT_TARGET = "EVENT";

export function presentNotification(item: NotificationItem, texts: NotificationTexts): ShellNotification | null {
  const title = typeof item.params.eventTitle === "string" ? item.params.eventTitle : null;
  if (title === null) return null;
  const href =
    item.target?.type === EVENT_TARGET
      ? ({ pathname: "/events/[eventId]", params: { eventId: item.target.id } } as const)
      : undefined;
  const base = { id: item.id, read: item.read, time: texts.relativeTime(item.createdAt), href };
  switch (item.type) {
    case "EVENT_REMINDER": {
      const minutes = typeof item.params.minutesUntilStart === "number" ? item.params.minutesUntilStart : 180;
      return { ...base, title: texts.reminderTitle(), body: texts.reminderBody(title, remainingText(minutes, texts)) };
    }
    case "EVENT_CANCELLED":
      return { ...base, title: texts.cancelledTitle(), body: texts.cancelledBody(title) };
    case "EVENT_UPDATED": {
      const start = item.params.scheduleChanged === true && typeof item.params.startsAt === "string" ? item.params.startsAt : null;
      const body = texts.updatedBody(title);
      return {
        ...base,
        title: texts.updatedTitle(),
        body: start === null ? body : `${body} ${texts.updatedSchedule(texts.dateTime(start))}`
      };
    }
    default:
      return null;
  }
}
