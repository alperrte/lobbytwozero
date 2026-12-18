import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getProfileCards } from "@/features/user/services/profile-api";
import en from "@/shared/lib/i18n/messages/en.json";
import { GameExperiences } from "./game-experiences";

const { useSession, experiences } = vi.hoisted(() => ({ useSession: vi.fn(), experiences: vi.fn() }));
vi.mock("@/features/auth", () => ({ useSession }));
vi.mock("../services/performance-api", () => ({ performanceApi: { experiences } }));
vi.mock("@/features/user/services/profile-api", () => ({ getProfileCards: vi.fn() }));
const cards = vi.mocked(getProfileCards);
const gameId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const authorId = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e01";
const otherAuthorId = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e02";
const item = (id: string, author: string) => ({
  id, authorId: author, gameId, gameTitle: "Example Game", hardware: { cpuName: "Ryzen 5 5600", gpuName: "RTX 3060", ramGb: 16 },
  resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 75, note: "Smooth", publishedAt: "2026-11-30T10:00:00Z", mine: false
});
const setup = () => render(<NextIntlClientProvider locale="en" messages={en} timeZone="UTC"><GameExperiences gameId={gameId} /></NextIntlClientProvider>);

describe("Game page performance experiences", () => {
  beforeEach(() => vi.resetAllMocks());
  it("asks guests to sign in without calling the API", () => {
    useSession.mockReturnValue({ status: "guest", me: null });
    setup();
    expect(screen.getByRole("link", { name: "Sign in." })).toHaveAttribute("href", "/en/login");
    expect(experiences).not.toHaveBeenCalled();
    expect(cards).not.toHaveBeenCalled();
  });
  it("lists only this game's experiences with the author and publish date, resolving authors in one batch", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 2, items: [item("e1", authorId), item("e2", authorId)] });
    cards.mockResolvedValue([{ userId: authorId, displayName: "Ada Player", username: "ada", avatar: null }]);
    setup();
    const [first, second] = await screen.findAllByTestId("experience-card");
    expect(first).toHaveTextContent("75");
    expect(await screen.findAllByText("Ada Player")).toHaveLength(2);
    expect(first).toHaveTextContent("Nov 30, 2026");
    expect(second).toHaveTextContent("Ada Player");
    expect(experiences).toHaveBeenCalledWith({ gameId, page: 0 }, expect.any(AbortSignal));
    expect(cards).toHaveBeenCalledTimes(1);
    expect(cards.mock.calls[0][0]).toEqual([authorId]);
  });
  it("shows a neutral label for authors the batch endpoint did not return", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 1, items: [item("e1", otherAuthorId)] });
    cards.mockResolvedValue([]);
    setup();
    expect(await screen.findByText(en.Hardware.author.unavailable)).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: /ada/i })).not.toBeInTheDocument();
  });
  it("renders older responses without authorId (or with null) using the neutral author label", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    const legacy: Partial<ReturnType<typeof item>> = item("e1", authorId);
    delete legacy.authorId;
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 2, items: [legacy, { ...item("e2", authorId), authorId: null }] });
    setup();
    const list = await screen.findAllByTestId("experience-card");
    expect(list).toHaveLength(2);
    expect(await screen.findAllByText(en.Hardware.author.unavailable)).toHaveLength(2);
    expect(screen.queryByRole("link", { name: /ada/i })).not.toBeInTheDocument();
    // Çözülecek kimlik yoksa User'a istek atılmaz.
    expect(cards).not.toHaveBeenCalled();
  });
  it("shows an honest empty state", async () => {
    useSession.mockReturnValue({ status: "authenticated", me: { accountId: "a1" } });
    experiences.mockResolvedValue({ page: 0, size: 12, hasNext: false, totalElements: 0, items: [] });
    setup();
    expect(await screen.findByText(/No performance experience has been shared/)).toBeInTheDocument();
  });
});
