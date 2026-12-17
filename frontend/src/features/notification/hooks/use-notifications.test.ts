import { act, renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { NotificationApi } from "../services/notification-api";
import type { NotificationItem } from "../types/notification.types";
import { useNotifications } from "./use-notifications";

const unread: NotificationItem = {
  id: "n-1",
  type: "EVENT_CANCELLED",
  params: { eventTitle: "Turnuva" },
  target: { type: "EVENT", id: "e-1" },
  read: false,
  createdAt: "2026-12-15T10:00:00Z"
};

function fakeApi(overrides: Partial<NotificationApi> = {}): NotificationApi {
  return {
    list: vi.fn().mockResolvedValue({ items: [unread], nextCursor: "next" }),
    unreadCount: vi.fn().mockResolvedValue(1),
    markRead: vi.fn().mockResolvedValue(undefined),
    markAllRead: vi.fn().mockResolvedValue(undefined),
    ...overrides
  };
}

describe("useNotifications", () => {
  it("oturum yokken hiç istek atmaz", () => {
    const api = fakeApi();
    const { result } = renderHook(() => useNotifications(null, api));
    expect(result.current.state).toBeNull();
    expect(api.unreadCount).not.toHaveBeenCalled();
  });

  it("sayacı açılışta alır, listeyi yalnız panel açılınca yükler", async () => {
    const api = fakeApi();
    const { result } = renderHook(() => useNotifications("acc-1", api));
    await waitFor(() => expect(result.current.state?.unreadCount).toBe(1));
    expect(api.list).not.toHaveBeenCalled();

    act(() => result.current.loadFirstPage());
    await waitFor(() => expect(result.current.state?.status).toBe("ready"));
    expect(result.current.state?.items).toHaveLength(1);
    expect(result.current.state?.nextCursor).toBe("next");
  });

  it("okundu işaretlemeyi iyimser uygular; hata olursa sayacı sunucudan yeniden alır", async () => {
    const api = fakeApi({ markRead: vi.fn().mockRejectedValue(new Error("down")) });
    const { result } = renderHook(() => useNotifications("acc-1", api));
    act(() => result.current.loadFirstPage());
    await waitFor(() => expect(result.current.state?.items).toHaveLength(1));
    await waitFor(() => expect(result.current.state?.unreadCount).toBe(1));

    act(() => result.current.markRead("n-1"));
    expect(result.current.state?.items[0].read).toBe(true);
    expect(result.current.state?.unreadCount).toBe(0);
    await waitFor(() => expect(result.current.state?.unreadCount).toBe(1));
    expect(api.unreadCount).toHaveBeenCalledTimes(3);
  });

  it("sonraki sayfayı tekrarsız ekler ve tümünü okundu yapar", async () => {
    const second = { ...unread, id: "n-2" };
    const api = fakeApi({
      list: vi
        .fn()
        .mockResolvedValueOnce({ items: [unread], nextCursor: "next" })
        .mockResolvedValueOnce({ items: [unread, second], nextCursor: null })
    });
    const { result } = renderHook(() => useNotifications("acc-1", api));
    act(() => result.current.loadFirstPage());
    await waitFor(() => expect(result.current.state?.status).toBe("ready"));
    act(() => result.current.loadMore());
    await waitFor(() => expect(result.current.state?.items).toHaveLength(2));
    expect(api.list).toHaveBeenLastCalledWith("next");

    act(() => result.current.markAllRead());
    expect(result.current.state?.items.every((item) => item.read)).toBe(true);
    expect(result.current.state?.unreadCount).toBe(0);
    expect(api.markAllRead).toHaveBeenCalledTimes(1);
  });

  it("liste alınamazsa hata durumuna geçer", async () => {
    const api = fakeApi({ list: vi.fn().mockRejectedValue(new Error("503")) });
    const { result } = renderHook(() => useNotifications("acc-1", api));
    act(() => result.current.loadFirstPage());
    await waitFor(() => expect(result.current.state?.status).toBe("error"));
  });
});
