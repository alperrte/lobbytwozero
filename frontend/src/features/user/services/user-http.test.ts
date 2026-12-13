import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";

const apiRequest = vi.fn();
vi.mock("@/shared/lib/api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/api/client")>()),
  apiRequest: (...args: unknown[]) => apiRequest(...args)
}));
const readCsrfCookie = vi.fn();
vi.mock("@/shared/lib/session/csrf", () => ({
  CSRF_HEADER: "X-XSRF-TOKEN",
  CSRF_PATH: "/csrf",
  readCsrfCookie: () => readCsrfCookie()
}));

import { userRequest } from "./user-http";

const PATH = "/api/v1/user/me/consents";

beforeEach(() => {
  apiRequest.mockReset();
  readCsrfCookie.mockReset();
});

describe("userRequest", () => {
  it("yazma isteğinde CSRF çerezi yoksa önce alır ve başlığa koyar", async () => {
    readCsrfCookie.mockReturnValueOnce(null).mockReturnValue("belirtec");
    apiRequest.mockResolvedValue(undefined);

    await userRequest(PATH, { method: "PUT", json: { version: 0 } });

    expect(apiRequest.mock.calls.map((call) => call[0])).toEqual(["/csrf", PATH]);
    expect(apiRequest.mock.calls[1]?.[1]).toMatchObject({
      headers: { "X-XSRF-TOKEN": "belirtec", "Content-Type": "application/json" },
      body: '{"version":0}'
    });
  });

  it("CSRF reddinde belirteci yenileyip yalnız bir kez daha dener", async () => {
    readCsrfCookie.mockReturnValue("eski");
    apiRequest.mockImplementation(async (path: string) => {
      if (path === PATH) throw new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" });
    });

    await expect(userRequest(PATH, { method: "DELETE" })).rejects.toMatchObject({ code: "CSRF_TOKEN_INVALID" });

    expect(apiRequest.mock.calls.map((call) => call[0])).toEqual([PATH, "/csrf", PATH]);
  });

  it("ağ hatasını NETWORK, beklenmeyen hatayı UNKNOWN yapar; iptali olduğu gibi bırakır", async () => {
    apiRequest.mockRejectedValueOnce(new TypeError("offline"));
    await expect(userRequest(PATH)).rejects.toMatchObject({ status: 0, code: "NETWORK" });
    apiRequest.mockRejectedValueOnce(new SyntaxError("json"));
    await expect(userRequest(PATH)).rejects.toMatchObject({ code: "UNKNOWN" });
    apiRequest.mockRejectedValueOnce(new DOMException("iptal", "AbortError"));
    await expect(userRequest(PATH)).rejects.toMatchObject({ name: "AbortError" });
  });
});
