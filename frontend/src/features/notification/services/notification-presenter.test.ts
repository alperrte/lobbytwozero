import { describe, expect, it } from "vitest";
import type { NotificationRecord } from "../types/notification.types";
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
  remainingText,
  type EventNotificationTexts
} from "./notification-presenter";

const texts: EventNotificationTexts = {
  reminderTitle: () => "Etkinliğin yaklaşıyor",
  reminderBody: (title, remaining) => `“${title}” etkinliğinin başlamasına ${remaining} kaldı.`,
  cancelledTitle: () => "Etkinlik iptal edildi",
  cancelledBody: (title) => `“${title}” etkinliği iptal edildi.`,
  updatedTitle: () => "Etkinlik güncellendi",
  updatedBody: (title) => `“${title}” etkinliğinin bilgileri güncellendi.`,
  updatedSchedule: (start) => `Yeni başlangıç: ${start}.`,
  hours: (count) => `${count} saat`,
  minutes: (count) => `${count} dakika`,
  dateTime: (iso) => `[${iso}]`
};

function item(type: NotificationRecord["type"], event?: NotificationRecord["event"]): NotificationRecord {
  return {
    id: "n-1",
    type,
    subjectId: "e-1",
    actorId: "u-1",
    count: 1,
    read: false,
    createdAt: "2026-12-15T10:00:00Z",
    updatedAt: "2026-12-15T10:00:00Z",
    event
  };
}

describe("newsTarget (haber bildirimleri)", () => {
  const CONTENT = "33333333-3333-4333-8333-333333333333";
  it("oy bildirimi Topluluk → Haberler detayını, yorum bildirimi detayı ve hedef yorumu açar", () => {
    const upvote = { ...item("NEWS_UPVOTED"), subjectId: CONTENT, news: { contentId: CONTENT } };
    expect(newsTarget(upvote)).toEqual({ pathname: "/community/news/[contentId]", params: { contentId: CONTENT } });
    const commented = { ...item("NEWS_COMMENTED"), subjectId: CONTENT, news: { contentId: CONTENT, commentId: "c-9", reply: true } };
    expect(newsTarget(commented)).toEqual({ pathname: "/community/news/[contentId]", params: { contentId: CONTENT }, query: { comment: "c-9" } });
  });

  it("news alanı yoksa konu kimliğine düşer; oy bildirimi yorum hedefi taşımaz", () => {
    const legacy = { ...item("NEWS_UPVOTED"), subjectId: CONTENT, news: { contentId: CONTENT, commentId: "c-1" } };
    expect(newsTarget(legacy)).toEqual({ pathname: "/community/news/[contentId]", params: { contentId: CONTENT } });
    expect(newsTarget({ ...item("NEWS_COMMENTED"), subjectId: CONTENT })).toEqual({ pathname: "/community/news/[contentId]", params: { contentId: CONTENT } });
  });

  it("yalnız haber türlerini haber bildirimi sayar; topluluk ve etkinlik sayılmaz", () => {
    expect(isNewsNotification({ type: "NEWS_UPVOTED" })).toBe(true);
    expect(isNewsNotification({ type: "NEWS_COMMENTED" })).toBe(true);
    expect(isNewsNotification({ type: "POST_COMMENTED" })).toBe(false);
    expect(isCommunityNotification({ type: "NEWS_COMMENTED" })).toBe(false);
    expect(isEventNotification({ type: "NEWS_UPVOTED" })).toBe(false);
  });
});

describe("communityTarget", () => {
  it("oy bildirimi gönderiyi, yorum bildirimi gönderiyi ve hedef yorumu açar", () => {
    const vote = { ...item("POST_DOWNVOTED"), subjectId: "p-1", actorId: null, community: { postId: "p-1" } };
    const comment = { ...item("POST_COMMENTED"), subjectId: "p-1", community: { postId: "p-1", commentId: "c-1" } };

    expect(communityTarget(vote)).toEqual({ pathname: "/community/posts/[postId]", params: { postId: "p-1" } });
    expect(communityTarget(comment)).toEqual({
      pathname: "/community/posts/[postId]",
      params: { postId: "p-1" },
      query: { comment: "c-1" }
    });
    expect(communityTarget({ ...item("POST_UPVOTED"), subjectId: "p-2" })).toEqual({
      pathname: "/community/posts/[postId]",
      params: { postId: "p-2" }
    });
  });

  it("yalnız topluluk türlerini topluluk bildirimi sayar", () => {
    expect(isCommunityNotification(item("POST_UPVOTED"))).toBe(true);
    expect(isCommunityNotification(item("POST_COMMENTED"))).toBe(true);
    expect(isCommunityNotification(item("EVENT_UPDATED"))).toBe(false);
    expect(isEventNotification(item("POST_DOWNVOTED"))).toBe(false);
  });
});

describe("remainingText", () => {
  it("3 saat ve üstünü '3 saat', altını saat ve dakika olarak yazar", () => {
    expect(remainingText(180, texts)).toBe("3 saat");
    expect(remainingText(80, texts)).toBe("1 saat 20 dakika");
    expect(remainingText(120, texts)).toBe("2 saat");
    expect(remainingText(45, texts)).toBe("45 dakika");
    expect(remainingText(0, texts)).toBe("1 dakika");
  });
});

describe("presentEventNotification", () => {
  it("hatırlatmayı gerçek kalan süreyle gösterir", () => {
    expect(presentEventNotification(item("EVENT_REMINDER", { title: "Turnuva", minutesUntilStart: 80 }), texts)).toEqual({
      title: "Etkinliğin yaklaşıyor",
      body: "“Turnuva” etkinliğinin başlamasına 1 saat 20 dakika kaldı."
    });
  });

  it("iptali ve güncellemeyi gösterir; zaman değiştiyse yeni başlangıcı ekler", () => {
    expect(presentEventNotification(item("EVENT_CANCELLED", { title: "Turnuva" }), texts)?.body).toBe(
      "“Turnuva” etkinliği iptal edildi."
    );
    expect(
      presentEventNotification(item("EVENT_UPDATED", { title: "Turnuva", scheduleChanged: false }), texts)?.body
    ).toBe("“Turnuva” etkinliğinin bilgileri güncellendi.");
    expect(
      presentEventNotification(
        item("EVENT_UPDATED", { title: "Turnuva", scheduleChanged: true, startsAt: "2026-12-20T18:00:00Z" }),
        texts
      )?.body
    ).toBe("“Turnuva” etkinliğinin bilgileri güncellendi. Yeni başlangıç: [2026-12-20T18:00:00Z].");
  });

  it("etkinlik dışı ya da adı olmayan kaydı çevirmez", () => {
    expect(presentEventNotification(item("MESSAGE"), texts)).toBeNull();
    expect(presentEventNotification(item("EVENT_CANCELLED"), texts)).toBeNull();
    expect(isEventNotification(item("EVENT_UPDATED"))).toBe(true);
    expect(isEventNotification(item("FRIEND_REQUEST"))).toBe(false);
  });
});

describe("donanım kaldırma bildirimleri", () => {
  const hardwareTexts = {
    reviewRemovedTitle: () => "Donanım incelemeniz kaldırıldı",
    reviewRemovedBody: (productName: string) => `${productName} incelemesi kaldırıldı.`,
    dealRemovedTitle: () => "Kampanyanız kaldırıldı",
    dealRemovedBody: (dealTitle: string) => `“${dealTitle}” kampanyası kaldırıldı.`
  };
  const review = { ...item("HARDWARE_REVIEW_REMOVED"), subjectId: "p-1", actorId: null, hardware: { productName: "Ekran kartı" } };
  const deal = { ...item("DEAL_POST_REMOVED"), subjectId: "d-1", actorId: null, hardware: { dealTitle: "SSD indirimi" } };

  it("ürün adını ve kampanya başlığını metne yerleştirir; adı olmayan kaydı çevirmez", () => {
    expect(presentHardwareNotification(review, hardwareTexts)).toEqual({
      title: "Donanım incelemeniz kaldırıldı",
      body: "Ekran kartı incelemesi kaldırıldı."
    });
    expect(presentHardwareNotification(deal, hardwareTexts)?.body).toBe("“SSD indirimi” kampanyası kaldırıldı.");
    expect(presentHardwareNotification(item("DEAL_POST_REMOVED"), hardwareTexts)).toBeNull();
    expect(presentHardwareNotification(item("MESSAGE"), hardwareTexts)).toBeNull();
  });

  it("incelemede ürün sayfasını, kampanyada kaldırılan gönderiyi değil listeyi açar", () => {
    expect(hardwareTarget(review)).toEqual({ pathname: "/hardware/[productId]", params: { productId: "p-1" } });
    expect(hardwareTarget(deal)).toBe("/hardware/campaigns");
    expect(isHardwareNotification(review)).toBe(true);
    expect(isHardwareNotification(item("POST_UPVOTED"))).toBe(false);
  });
});
