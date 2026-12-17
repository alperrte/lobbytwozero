import { describe, expect, it } from "vitest";
import type { NotificationItem } from "../types/notification.types";
import { presentNotification, remainingText, type NotificationTexts } from "./notification-presenter";

const texts: NotificationTexts = {
  reminderTitle: () => "Etkinliğin yaklaşıyor",
  reminderBody: (title, remaining) => `Kayıtlı olduğun ${title} etkinliğinin başlamasına ${remaining} kaldı.`,
  cancelledTitle: () => "Etkinlik iptal edildi",
  cancelledBody: (title) => `Kayıtlı olduğun ${title} etkinliği iptal edildi.`,
  updatedTitle: () => "Etkinlik güncellendi",
  updatedBody: (title) => `Kayıtlı olduğun ${title} etkinliğinin bilgileri güncellendi.`,
  updatedSchedule: (start) => `Yeni başlangıç: ${start}.`,
  hours: (count) => `${count} saat`,
  minutes: (count) => `${count} dakika`,
  dateTime: (iso) => `[${iso}]`,
  relativeTime: () => "az önce"
};

function item(type: string, params: Record<string, unknown>): NotificationItem {
  return {
    id: "n-1",
    type,
    params: { eventTitle: "Turnuva", ...params },
    target: { type: "EVENT", id: "e-1" },
    read: false,
    createdAt: "2026-12-15T10:00:00Z"
  };
}

describe("remainingText", () => {
  it("3 saat ve üstünü '3 saat', altını saat ve dakika olarak yazar", () => {
    expect(remainingText(180, texts)).toBe("3 saat");
    expect(remainingText(80, texts)).toBe("1 saat 20 dakika");
    expect(remainingText(120, texts)).toBe("2 saat");
    expect(remainingText(45, texts)).toBe("45 dakika");
    expect(remainingText(0, texts)).toBe("1 dakika");
  });
});

describe("presentNotification", () => {
  it("hatırlatmayı gerçek kalan süreyle ve etkinlik bağlantısıyla gösterir", () => {
    const shown = presentNotification(item("EVENT_REMINDER", { minutesUntilStart: 80 }), texts);
    expect(shown).toMatchObject({
      title: "Etkinliğin yaklaşıyor",
      body: "Kayıtlı olduğun Turnuva etkinliğinin başlamasına 1 saat 20 dakika kaldı.",
      read: false,
      time: "az önce",
      href: { pathname: "/events/[eventId]", params: { eventId: "e-1" } }
    });
  });

  it("iptali ve güncellemeyi gösterir; zaman değiştiyse yeni başlangıcı ekler", () => {
    expect(presentNotification(item("EVENT_CANCELLED", {}), texts)?.body).toBe(
      "Kayıtlı olduğun Turnuva etkinliği iptal edildi."
    );
    expect(presentNotification(item("EVENT_UPDATED", { scheduleChanged: false }), texts)?.body).toBe(
      "Kayıtlı olduğun Turnuva etkinliğinin bilgileri güncellendi."
    );
    expect(
      presentNotification(item("EVENT_UPDATED", { scheduleChanged: true, startsAt: "2026-12-20T18:00:00Z" }), texts)?.body
    ).toBe("Kayıtlı olduğun Turnuva etkinliğinin bilgileri güncellendi. Yeni başlangıç: [2026-12-20T18:00:00Z].");
  });

  it("bilinmeyen türü ya da adı olmayan kaydı göstermez", () => {
    expect(presentNotification(item("POST_LIKED", {}), texts)).toBeNull();
    expect(presentNotification({ ...item("EVENT_CANCELLED", {}), params: {} }, texts)).toBeNull();
    expect(presentNotification({ ...item("EVENT_CANCELLED", {}), target: null }, texts)?.href).toBeUndefined();
  });
});
