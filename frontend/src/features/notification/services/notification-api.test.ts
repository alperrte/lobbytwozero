import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";

const apiRequest = vi.fn();
vi.mock("@/shared/lib/api/client", async (original) => ({
  ...(await original<typeof import("@/shared/lib/api/client")>()),
  apiRequest: (...args: unknown[]) => apiRequest(...args)
}));
let cookie: string | null = "token-1";
vi.mock("@/shared/lib/session/csrf", () => ({
  CSRF_HEADER: "X-CSRF-Token",
  CSRF_PATH: "/api/v1/auth/csrf",
  readCsrfCookie: () => cookie
}));

const { notificationApi } = await import("./notification-api");

describe("notificationApi", () => {
  beforeEach(() => {
    cookie = "token-1";
    apiRequest.mockReset().mockResolvedValue(undefined);
  });

  it("listeyi önbelleksiz ister", async () => {
    await notificationApi.list();
    expect(apiRequest).toHaveBeenCalledWith(
      "/api/v1/notification/notifications?limit=30",
      expect.objectContaining({ cache: "no-store" })
    );
  });

  it("okundu isteklerini CSRF başlığıyla gönderir", async () => {
    await notificationApi.markRead("n 1");
    await notificationApi.markAllRead("c1");
    await notificationApi.markAllRead();

    expect(apiRequest.mock.calls.map(([path]) => path)).toEqual([
      "/api/v1/notification/notifications/n%201/read",
      "/api/v1/notification/notifications/read-all?subjectId=c1",
      "/api/v1/notification/notifications/read-all"
    ]);
    expect(apiRequest.mock.calls[0]?.[1]).toMatchObject({ method: "POST", headers: { "X-CSRF-Token": "token-1" } });
  });

  it("CSRF reddinde çerezi yenileyip bir kez tekrarlar, başka hatayı tekrarlamaz", async () => {
    apiRequest.mockRejectedValueOnce(new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" }));
    await notificationApi.markAllRead();
    expect(apiRequest).toHaveBeenCalledTimes(3);

    apiRequest.mockReset().mockRejectedValue(new ApiHttpError(500, {}));
    await expect(notificationApi.markAllRead()).rejects.toBeInstanceOf(ApiHttpError);
    expect(apiRequest).toHaveBeenCalledTimes(1);
  });

  it("CSRF çerezi alınamazsa isteği göndermez", async () => {
    cookie = null;
    await expect(notificationApi.markAllRead()).rejects.toBeInstanceOf(ApiHttpError);
    expect(apiRequest.mock.calls.map(([path]) => path)).toEqual(["/api/v1/auth/csrf"]);
  });
});
