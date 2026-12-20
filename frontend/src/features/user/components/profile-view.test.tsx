import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { CSRF_PATH } from "@/shared/lib/session/csrf";

const ME = "0b5d6f0e-1c2d-4e3f-8a9b-0c1d2e3f4a5b";
const FRIEND = "1c6e7a1f-2d3e-4f5a-9b0c-1d2e3f4a5b6c";
const POST = "2d7f8b2a-3e4f-4a6b-8c1d-2e3f4a5b6c7d";

vi.mock("@/features/auth", () => ({
  useRequireSession: () => ({ status: "authenticated", me: { accountId: "0b5d6f0e-1c2d-4e3f-8a9b-0c1d2e3f4a5b" } })
}));
const search = { value: new URLSearchParams() };
const replace = vi.fn();
vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/profil",
  useSearchParams: () => search.value,
  useRouter: () => ({ replace, push: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));
// Gönderilerim paneli Community'nin kendi testlerinde doğrulanır; burada yalnız sekme bağlantısı sınanır.
vi.mock("@/features/community", () => ({ MyPostsPanel: () => <p>gönderilerim-paneli</p> }));
vi.mock("@/features/content", () => ({ ProfileNewsPanel: () => <p>haberler-paneli</p> }));
vi.mock("@/features/performance/components/my-experiences", () => ({
  MyExperiences: ({ accountId }: { accountId: string }) => <p>deneyimler:{accountId}</p>
}));

vi.mock("@/features/hardware/components/my-hardware-reviews", () => ({
  MyHardwareReviews: () => <p>donanim-degerlendirmeleri</p>
}));

const apiRequest = vi.fn();
vi.mock("@/shared/lib/api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/api/client")>()),
  apiRequest: (...args: unknown[]) => apiRequest(...args)
}));

import { ProfileView } from "./profile-view";

type Responses = Record<string, unknown>;

const filled: Responses = {
  [CSRF_PATH]: undefined,
  "/api/v1/user/me": {
    username: "ada_01",
    displayName: "Ada",
    bio: "merhaba",
    country: "TR",
    playerTypes: [],
    favoriteGenres: [],
    favoritePlatforms: [],
    version: 3
  },
  "/api/v1/user/me/linked-accounts": { accounts: [{ provider: "STEAM", linked: true, showOnProfile: false }] },
  [`/api/v1/user/profiles/${ME}`]: { summary: { reviews: { status: "AVAILABLE", count: 7 } } },
  "/api/v1/user/me/onboarding": { completed: true, completedAt: null, missing: [], version: 3 },
  "/api/v1/library/entries/statistics": { totalGames: 4, favoriteGames: 2, completedGames: 1 },
  "/api/v1/social/friends?limit=50": { items: [{ friendId: FRIEND, since: "2026-01-02T00:00:00Z" }] },
  "/api/v1/user/profiles/batch": { items: [{ userId: FRIEND, username: "grace", displayName: "Grace" }] },
  "/api/v1/hardware/profiles/statistics": {
    totalProfiles: 1,
    profilesByDeviceType: { DESKTOP: 1 },
    totalComponentUnits: 5,
    recordedRamCapacityGb: 32
  },
  "/api/v1/performance/stats": {
    sessionCount: 2,
    sampleCount: 90,
    metrics: [{ metric: "fps", unit: "fps", sessionCount: 2, avg: 61.5, min: 30, max: 90 }]
  },
  [`/api/v1/community/users/${ME}/posts?limit=5&sort=NEWEST`]: {
    items: [{ id: POST, title: "İlk yazım", body: "gövde", createdAt: "2026-03-04T00:00:00Z", likeCount: 1 }]
  }
};

const empty: Responses = {
  ...filled,
  "/api/v1/library/entries/statistics": { totalGames: 0 },
  "/api/v1/social/friends?limit=50": { items: [] },
  "/api/v1/hardware/profiles/statistics": { totalProfiles: 0 },
  "/api/v1/performance/stats": { sessionCount: 0 },
  [`/api/v1/community/users/${ME}/posts?limit=5&sort=NEWEST`]: { items: [] }
};

function serve(responses: Responses) {
  apiRequest.mockImplementation(async (path: string) => {
    if (path in responses) return responses[path];
    throw new ApiHttpError(503, {});
  });
}

function renderIt() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ProfileView />
    </NextIntlClientProvider>
  );
}

function openTab(name: string) {
  fireEvent.click(screen.getByRole("tab", { name }));
  return within(screen.getByRole("tabpanel"));
}

beforeEach(() => {
  apiRequest.mockReset();
  replace.mockReset();
  search.value = new URLSearchParams();
});
afterEach(cleanup);

describe("ProfileView", () => {
  it("genel bakışta profili ve her sekmede kendi verisini gösterir", async () => {
    serve(filled);
    renderIt();

    expect(await screen.findByText("merhaba")).toBeInTheDocument();
    expect(screen.getByText(tr.Profile.steam.linkedPrivate)).toBeInTheDocument();

    expect(await openTab(tr.Profile.tabs.activity).findByRole("link", { name: "İlk yazım" })).toBeInTheDocument();
    expect(await openTab(tr.Profile.tabs.games).findByText(tr.Profile.games.favorite)).toBeInTheDocument();
    expect(await openTab(tr.Profile.tabs.friends).findByText("Grace")).toBeInTheDocument();
    const hardware = openTab(tr.Profile.tabs.hardware);
    expect(await hardware.findByText(tr.Profile.hardware.components)).toBeInTheDocument();
    expect(await hardware.findByText(/61,5 fps/)).toBeInTheDocument();
    expect(openTab(tr.Profile.tabs.performanceReviews).getByText(`deneyimler:${ME}`)).toBeInTheDocument();
    // Haberler sekmesi (eski "İçeriklerim" yerine): kendi yayımlanmış haberleri; seçilince adreste tutulur.
    expect(openTab(tr.Profile.tabs.news).getByText("haberler-paneli")).toBeInTheDocument();
    expect(replace).toHaveBeenLastCalledWith("/tr/profil?tab=news", { scroll: false });
  });

  it("boş veride her sekme boş durumunu gösterir", async () => {
    serve(empty);
    renderIt();
    await screen.findByText("merhaba");

    expect(await openTab(tr.Profile.tabs.activity).findByRole("link", { name: tr.Profile.activity.start.posts }))
      .toBeInTheDocument();
    expect(await openTab(tr.Profile.tabs.games).findByRole("link", { name: tr.Profile.games.browse }))
      .toBeInTheDocument();
    expect(await openTab(tr.Profile.tabs.friends).findByText(tr.Profile.friendsTab.empty)).toBeInTheDocument();
    expect(await openTab(tr.Profile.tabs.hardware).findByRole("link", { name: tr.Profile.hardware.add }))
      .toBeInTheDocument();
  });

  it("Gönderilerim profil sekmesidir: adresten açılır, sekme değişince adres temizlenir", async () => {
    search.value = new URLSearchParams("tab=posts&q=harita");
    serve(empty);
    renderIt();
    await screen.findByText("@ada_01");
    expect(screen.getByRole("tab", { selected: true })).toHaveTextContent(tr.Profile.tabs.posts);
    expect(within(screen.getByRole("tabpanel")).getByText("gönderilerim-paneli")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("tab", { name: tr.Profile.tabs.overview }));
    expect(replace).toHaveBeenLastCalledWith("/tr/profil", { scroll: false });
  });

  it("Gönderilerim sekmesine geçince sekme adrese yazılır (geri dönüşte aynı sekme açılır)", async () => {
    serve(empty);
    renderIt();
    await screen.findByText("merhaba");
    expect(openTab(tr.Profile.tabs.posts).getByText("gönderilerim-paneli")).toBeInTheDocument();
    expect(replace).toHaveBeenLastCalledWith("/tr/profil?tab=posts", { scroll: false });
  });

  it("sekmeler ok, Home ve End tuşlarıyla gezilir", async () => {
    serve(empty);
    renderIt();
    await screen.findByText("merhaba");
    const list = screen.getByRole("tablist");
    const selected = () => screen.getByRole("tab", { selected: true }).textContent;

    fireEvent.keyDown(list, { key: "ArrowLeft" });
    expect(selected()).toBe(tr.Profile.tabs.friends);
    fireEvent.keyDown(list, { key: "ArrowRight" });
    expect(selected()).toBe(tr.Profile.tabs.overview);
    fireEvent.keyDown(list, { key: "End" });
    expect(selected()).toBe(tr.Profile.tabs.friends);
    fireEvent.keyDown(list, { key: "Home" });
    expect(selected()).toBe(tr.Profile.tabs.overview);
  });

  it("Donanım ve Performans Değerlendirmelerim sekmeleri kendi profilinde Donanım'dan sonra sırayla gelir ve kendi panellerini açar", async () => {
    serve(empty);
    renderIt();
    await screen.findByText("merhaba");
    const names = screen.getAllByRole("tab").map((tab) => tab.textContent);
    const at = names.indexOf(tr.Profile.tabs.hardwareReviews);
    expect(tr.Profile.tabs.hardwareReviews).toBe("Donanım Değerlendirmelerim");
    expect(at).toBeGreaterThan(-1);
    expect(names[at - 1]).toBe(tr.Profile.tabs.hardware);
    expect(names[at + 1]).toBe(tr.Profile.tabs.performanceReviews);
    expect(names[at + 2]).toBe(tr.Profile.tabs.friends);
    expect(names).not.toContain("Performans");
    expect(tr.Profile.tabs.performanceReviews).toBe("Performans Değerlendirmelerim");
    expect(openTab(tr.Profile.tabs.hardwareReviews).getByText("donanim-degerlendirmeleri")).toBeInTheDocument();
  });

  it("bir bölüm düşerse yalnız o bölüm tekrar denenir", async () => {
    apiRequest.mockImplementation(async (path: string) => {
      if (path === "/api/v1/library/entries/statistics") throw new ApiHttpError(503, {});
      return filled[path];
    });
    renderIt();
    await screen.findByText("merhaba");
    const games = openTab(tr.Profile.tabs.games);
    const retry = await games.findByRole("button", { name: tr.Profile.remote.retry });

    serve(filled);
    fireEvent.click(retry);

    expect(await games.findByText(tr.Profile.games.favorite)).toBeInTheDocument();
  });

  it("profil okunamazsa hata ekranı tekrar denemeyle düzelir", async () => {
    serve({});
    renderIt();
    const retry = await screen.findByRole("button", { name: tr.Profile.retry });

    serve(filled);
    fireEvent.click(retry);

    expect(await screen.findByText("merhaba")).toBeInTheDocument();
  });
});
