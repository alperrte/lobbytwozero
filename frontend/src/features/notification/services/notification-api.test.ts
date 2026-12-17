import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";

const apiRequest = vi.hoisted(() => vi.fn());
const readCsrfCookie = vi.hoisted(() => vi.fn());

vi.mock("@/shared/lib/api/client", async (original) => ({
  ...(await original<typeof import("@/shared/lib/api/client")>()),
  apiRequest
}));
vi.mock("@/shared/lib/session/csrf", () => ({
  CSRF_HEADER: "X-XSRF-TOKEN",
  CSRF_PATH: "/api/v1/auth/csrf",
  readCsrfCookie
}));

import { notificationApi, parseNotification, parsePage } from "./notification-api";

describe("notificationApi", () => {
  beforeEach(() => {
    apiRequest.mockReset();
    readCsrfCookie.mockReset();
  });

  it("listeyi sayfa boyutu ve imleçle ister; bozuk kayıtları atlar", async () => {
    apiRequest.mockResolvedValue({
      items: [
        { id: "n-1", type: "EVENT_CANCELLED", params: { eventTitle: "T" }, target: { type: "EVENT", id: "e-1" }, read: false, createdAt: "2026-12-15T10:00:00Z" },
        { id: 5, type: "EVENT_CANCELLED" }
      ],
      nextCursor: "abc"
    });
    const page = await notificationApi.list("abc");
    expect(apiRequest.mock.calls[0][0]).toBe("/api/v1/notification/notifications?limit=20&cursor=abc");
    expect(page.items).toHaveLength(1);
    expect(page.nextCursor).toBe("abc");
  });

  it("okunmamış sayısını doğrular", async () => {
    apiRequest.mockResolvedValueOnce({ unreadCount: 4 }).mockResolvedValueOnce({ unreadCount: "x" });
    expect(await notificationApi.unreadCount()).toBe(4);
    expect(await notificationApi.unreadCount()).toBe(0);
  });

  it("okundu işaretlemeyi CSRF başlığıyla gönderir; geçersiz CSRF'de bir kez yeniler", async () => {
    readCsrfCookie.mockReturnValueOnce("old").mockReturnValueOnce("fresh");
    apiRequest
      .mockRejectedValueOnce(new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" }))
      .mockResolvedValueOnce(undefined)
      .mockResolvedValueOnce(undefined);
    await notificationApi.markRead("n 1");
    const [path, init] = apiRequest.mock.calls[2];
    expect(path).toBe("/api/v1/notification/notifications/n%201/read");
    expect(init).toMatchObject({ method: "POST", headers: { "X-XSRF-TOKEN": "fresh" } });
  });

  it("tümünü okundu yapar", async () => {
    readCsrfCookie.mockReturnValue("token");
    apiRequest.mockResolvedValue(undefined);
    await notificationApi.markAllRead();
    expect(apiRequest.mock.calls[0][0]).toBe("/api/v1/notification/notifications/read-all");
  });

  it("biçimi bozuk yanıtı boş sayfa sayar", () => {
    expect(parsePage(null)).toEqual({ items: [], nextCursor: null });
    expect(parseNotification({ id: "n", type: "T", read: true, createdAt: "x", params: [], target: "e" })).toEqual({
      id: "n", type: "T", read: true, createdAt: "x", params: {}, target: null
    });
  });
});
