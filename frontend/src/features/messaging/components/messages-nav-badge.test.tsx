import { act, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";

const unreadTotal = vi.fn();
vi.mock("../services/messaging-api", () => ({ messagingApi: { unreadTotal } }));

let status = "authenticated";
vi.mock("@/features/auth", () => ({ useSession: () => ({ status }) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({ usePathname: () => "/" }));

const { MessagesNavBadge } = await import("./messages-nav-badge");
const { announceUnreadChanged, UNREAD_POLL_MS } = await import("../hooks/use-unread-total");

async function renderBadge() {
  render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <MessagesNavBadge />
    </NextIntlClientProvider>
  );
  await act(async () => {});
}

describe("MessagesNavBadge", () => {
  beforeEach(() => {
    status = "authenticated";
    unreadTotal.mockReset();
    vi.useFakeTimers();
  });
  afterEach(() => vi.useRealTimers());

  it("toplamı gösterir; olayla ve aralıkla yeniler", async () => {
    unreadTotal.mockResolvedValueOnce({ unreadCount: 3 }).mockResolvedValueOnce({ unreadCount: 100 }).mockResolvedValue({ unreadCount: 0 });
    await renderBadge();
    expect(screen.getByText("3")).toBeInTheDocument();

    await act(async () => announceUnreadChanged());
    expect(screen.getByText("99+")).toBeInTheDocument();

    await act(async () => vi.advanceTimersByTime(UNREAD_POLL_MS));
    expect(screen.queryByText("99+")).not.toBeInTheDocument();
  });

  it("hata olursa son değeri korur", async () => {
    unreadTotal.mockResolvedValueOnce({ unreadCount: 2 }).mockRejectedValue(new Error("down"));
    await renderBadge();
    await act(async () => announceUnreadChanged());
    expect(screen.getByText("2")).toBeInTheDocument();
  });

  it("misafirde istek atmaz", async () => {
    status = "guest";
    await renderBadge();
    expect(unreadTotal).not.toHaveBeenCalled();
  });
});
