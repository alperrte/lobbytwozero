import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import en from "@/shared/lib/i18n/messages/en.json";
import { GameExperiences } from "./game-experiences";

const { useSession, experiences } = vi.hoisted(() => ({ useSession: vi.fn(), experiences: vi.fn() }));
vi.mock("@/features/auth", () => ({ useSession }));
vi.mock("../services/performance-api", () => ({ performanceApi: { experiences } }));
const gameId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const setup = () => render(<NextIntlClientProvider locale="en" messages={en}><GameExperiences gameId={gameId} /></NextIntlClientProvider>);

describe("Game page performance experiences", () => {
  beforeEach(() => vi.resetAllMocks());
  it("asks guests to sign in without calling the API", () => {
    useSession.mockReturnValue({ status: "guest", me: null });
    setup();
    expect(screen.getByRole("link", { name: "Sign in." })).toHaveAttribute("href", "/en/login");
    expect(experiences).not.toHaveBeenCalled();
  });
  it("lists only this game's experiences for a signed-in player", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 1, items: [{
      id: "e1", gameId, gameTitle: "Example Game", hardware: { cpuName: "Ryzen 5 5600", gpuName: "RTX 3060", ramGb: 16 },
      resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 75, note: "Smooth", publishedAt: "2026-11-30T10:00:00Z", matchReasons: [], mine: false
    }] });
    setup();
    expect(await screen.findByTestId("experience-card")).toHaveTextContent("75");
    expect(experiences).toHaveBeenCalledWith({ gameId, page: 0 }, expect.any(AbortSignal));
  });
  it("shows an honest empty state", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 0, items: [] });
    setup();
    expect(await screen.findByText(/No performance experience has been shared/)).toBeInTheDocument();
  });
});
