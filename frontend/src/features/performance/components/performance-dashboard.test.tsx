import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import en from "@/shared/lib/i18n/messages/en.json";
import { PerformanceDashboard } from "./performance-dashboard";

const { requireSession, hub, history } = vi.hoisted(() => ({ requireSession: vi.fn(), hub: vi.fn(), history: vi.fn() }));
vi.mock("@/features/auth", () => ({ useRequireSession: requireSession }));
vi.mock("@/features/recommendation", () => ({ RecommendationShortcut: () => null }));
vi.mock("./experience-hub", () => ({ ExperienceHub: ({ accountId }: { accountId: string }) => { hub(accountId); return <p>{accountId}</p>; } }));
vi.mock("./device-list", () => ({ DeviceList: () => <p>devices</p> }));
vi.mock("./session-history", () => ({ SessionHistory: ({ accountId }: { accountId: string }) => { history(accountId); return null; } }));
vi.mock("./performance-privacy", () => ({ PerformancePrivacy: () => null }));
const setup = () => render(<NextIntlClientProvider locale="en" messages={en}><PerformanceDashboard /></NextIntlClientProvider>);
describe("Performance dashboard access", () => {
  beforeEach(() => vi.clearAllMocks());
  it.each(["loading", "guest"])("does not mount any private consumers while %s", (status) => {
    requireSession.mockReturnValue({ status, me: null });
    setup();
    expect(screen.getByRole("status")).toBeInTheDocument();
    expect(hub).not.toHaveBeenCalled();
    expect(history).not.toHaveBeenCalled();
  });
  it("keeps private records behind a toggle and keys consumers to the verified session account", () => {
    requireSession.mockReturnValue({ status: "authenticated", me: { accountId: "first-owner" } });
    const view = setup();
    expect(hub).toHaveBeenLastCalledWith("first-owner");
    expect(history).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "My private records and privacy" }));
    expect(history).toHaveBeenLastCalledWith("first-owner");
    requireSession.mockReturnValue({ status: "authenticated", me: { accountId: "second-owner" } });
    view.rerender(<NextIntlClientProvider locale="en" messages={en}><PerformanceDashboard /></NextIntlClientProvider>);
    expect(screen.queryByText("first-owner")).not.toBeInTheDocument();
    expect(hub).toHaveBeenLastCalledWith("second-owner");
  });
});
