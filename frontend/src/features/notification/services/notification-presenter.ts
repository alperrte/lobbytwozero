import type { NotificationRecord } from "../types/notification.types";

/**
 * Etkinlik bildirimini menü metnine çevirir. Metin sunucudan gelmez: tür bir çeviri anahtarına, `event` alanları şablon
 * değişkenlerine karşılık gelir. Etkinlik adı kullanıcı içeriğidir ve yalnız düz metin olarak yerleştirilir. Etkinlik
 * bildirimi değilse ya da adı yoksa `null` döner.
 */
export type EventNotificationTexts = {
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
};

export type PresentedEventNotification = { title: string; body: string };

/** Kalan süre: 3 saat ve üstü "3 saat"; altında saat ve dakika ("1 saat 20 dakika", "45 dakika"). */
export function remainingText(
  minutesUntilStart: number,
  texts: Pick<EventNotificationTexts, "hours" | "minutes">
): string {
  const total = Math.min(180, Math.max(1, Math.round(minutesUntilStart)));
  const hours = Math.floor(total / 60);
  const minutes = total % 60;
  if (hours === 0) return texts.minutes(minutes);
  return minutes === 0 ? texts.hours(hours) : `${texts.hours(hours)} ${texts.minutes(minutes)}`;
}

export function isCommunityNotification(item: Pick<NotificationRecord, "type">): boolean {
  return item.type === "POST_UPVOTED" || item.type === "POST_DOWNVOTED" || item.type === "POST_COMMENTED";
}

/**
 * Topluluk bildiriminin açacağı yer: oy bildirimi gönderiyi, yorum bildirimi gönderiyi ve hedef yorumu
 * (`?comment=`) açar. Bağlantıyı sunucu üretmez; erişim kararı gönderi ve yorum açılırken Community'dedir.
 */
export function communityTarget(item: NotificationRecord) {
  const postId = item.community?.postId ?? item.subjectId;
  const commentId = item.type === "POST_COMMENTED" ? item.community?.commentId : undefined;
  return commentId
    ? ({ pathname: "/community/posts/[postId]", params: { postId }, query: { comment: commentId } } as const)
    : ({ pathname: "/community/posts/[postId]", params: { postId } } as const);
}

export function isNewsNotification(item: Pick<NotificationRecord, "type">): boolean {
  return item.type === "NEWS_UPVOTED" || item.type === "NEWS_COMMENTED";
}

/**
 * Haber bildiriminin açacağı yer: Topluluk → Haberler → haber detayı; yorum bildirimi hedef yorumu (`?comment=`) da
 * açar. Bağlantıyı sunucu üretmez; erişim kararı haber açılırken content-service'tedir.
 */
export function newsTarget(item: NotificationRecord) {
  const contentId = item.news?.contentId ?? item.subjectId;
  const commentId = item.type === "NEWS_COMMENTED" ? item.news?.commentId : undefined;
  return commentId
    ? ({ pathname: "/community/news/[contentId]", params: { contentId }, query: { comment: commentId } } as const)
    : ({ pathname: "/community/news/[contentId]", params: { contentId } } as const);
}

export function isEventNotification(item: Pick<NotificationRecord, "type">): boolean {
  return item.type === "EVENT_REMINDER" || item.type === "EVENT_CANCELLED" || item.type === "EVENT_UPDATED";
}

export function presentEventNotification(
  item: NotificationRecord,
  texts: EventNotificationTexts
): PresentedEventNotification | null {
  const title = item.event?.title;
  if (!title) return null;
  switch (item.type) {
    case "EVENT_REMINDER": {
      const minutes = typeof item.event?.minutesUntilStart === "number" ? item.event.minutesUntilStart : 180;
      return { title: texts.reminderTitle(), body: texts.reminderBody(title, remainingText(minutes, texts)) };
    }
    case "EVENT_CANCELLED":
      return { title: texts.cancelledTitle(), body: texts.cancelledBody(title) };
    case "EVENT_UPDATED": {
      const start = item.event?.scheduleChanged === true ? item.event.startsAt : undefined;
      const body = texts.updatedBody(title);
      return {
        title: texts.updatedTitle(),
        body: start ? `${body} ${texts.updatedSchedule(texts.dateTime(start))}` : body
      };
    }
    default:
      return null;
  }
}

export function isHardwareNotification(item: Pick<NotificationRecord, "type">): boolean {
  return item.type === "HARDWARE_REVIEW_REMOVED" || item.type === "DEAL_POST_REMOVED";
}

export type HardwareNotificationTexts = {
  reviewRemovedTitle: () => string;
  reviewRemovedBody: (productName: string) => string;
  dealRemovedTitle: () => string;
  dealRemovedBody: (dealTitle: string) => string;
};

/**
 * Kaldırma bildirimini menü metnine çevirir. Ürün adı ve kampanya başlığı yalnız düz metin olarak yerleştirilir.
 * Donanım bildirimi değilse ya da adı yoksa `null` döner.
 */
export function presentHardwareNotification(
  item: NotificationRecord,
  texts: HardwareNotificationTexts
): { title: string; body: string } | null {
  if (item.type === "HARDWARE_REVIEW_REMOVED") {
    const productName = item.hardware?.productName;
    return productName ? { title: texts.reviewRemovedTitle(), body: texts.reviewRemovedBody(productName) } : null;
  }
  if (item.type === "DEAL_POST_REMOVED") {
    const dealTitle = item.hardware?.dealTitle;
    return dealTitle ? { title: texts.dealRemovedTitle(), body: texts.dealRemovedBody(dealTitle) } : null;
  }
  return null;
}

/**
 * İnceleme bildirimi ürün sayfasını açar. Kaldırılan kampanyanın ayrıntı sayfası artık bulunmadığı için kampanya
 * bildirimi listeye gider.
 */
export function hardwareTarget(item: NotificationRecord) {
  return item.type === "HARDWARE_REVIEW_REMOVED"
    ? ({ pathname: "/hardware/[productId]", params: { productId: item.subjectId } } as const)
    : ("/hardware/campaigns" as const);
}
