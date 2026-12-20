import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { CSRF_HEADER, CSRF_PATH } from "@/shared/lib/session/csrf";

const ME = "0b5d6f0e-1c2d-4e3f-8a9b-0c1d2e3f4a5b";
const POST = "2d7f8b2a-3e4f-4a6b-8c1d-2e3f4a5b6c7d";
const REPOST = "3e8a9c3b-4f5a-4b7c-9d2e-3f4a5b6c7d8e";
const NEWS = "4f9bad4c-5a6b-4c8d-8e3f-4a5b6c7d8e9f";
const REMOVED_NEWS = "5a0cbe5d-6b7c-4d9e-9f4a-5b6c7d8e9f0a";
const REVIEW = "6b1dcf6e-7c8d-4eaf-8a5b-6c7d8e9f0a1b";
const ARCHIVED_REVIEW = "7c2ed07f-8d9e-4fb0-9b6c-7d8e9f0a1b2c";
const GAME = "8d3fe180-9eaf-40c1-8c7d-8e9f0a1b2c3d";
const PRODUCT = "9e40f291-afb0-41d2-9d8e-9f0a1b2c3d4e";
const LISTING = "a051a3a2-b0c1-42e3-8e9f-0a1b2c3d4e5f";
const PARTICIPATION = "b162b4b3-c1d2-43f4-9fa0-1b2c3d4e5f60";
const EVENT = "c273c5c4-d2e3-4405-80b1-2c3d4e5f6071";

vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/profil",
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

const apiRequest = vi.fn();
vi.mock("@/shared/lib/api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/shared/lib/api/client")>()),
  apiRequest: (...args: unknown[]) => apiRequest(...args)
}));

import { ProfileActivity } from "./profile-activity";

const t = tr.Profile.activity;
const POSTS_PATH = `/api/v1/community/users/${ME}/posts?limit=5&sort=NEWEST`;
const NEWS_PATH = "/api/v1/content/me/contents?limit=5";
const REVIEWS_PATH = "/api/v1/review/reviews/mine?page=0&size=5";
const HARDWARE_PATH = "/api/v1/hardware/reviews/mine?page=0&size=100";
const LISTINGS_PATH = "/api/v1/lfp/listings/mine?limit=5";
const EVENTS_PATH = "/api/v1/event/me/participations?eventState=ALL&page=0&size=5";

type Init = { method?: string; headers?: Record<string, string> };

/** Okumalar yolla, yazmalar "YÖNTEM yol" anahtarıyla eşlenir; değer işlevse her çağrıda yeniden hesaplanır. */
function serve(responses: Record<string, unknown>) {
  apiRequest.mockImplementation(async (path: string, init: Init = {}) => {
    const key = init.method && init.method !== "GET" ? `${init.method} ${path}` : path;
    if (!(key in responses)) throw new ApiHttpError(503, {});
    const handler = responses[key];
    return typeof handler === "function" ? (handler as (i: Init) => unknown)(init) : handler;
  });
}

function calls(method: string, path: string) {
  return apiRequest.mock.calls.filter(([p, init]) => p === path && ((init as Init | undefined)?.method ?? "GET") === method);
}

function renderIt() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ProfileActivity userId={ME} />
    </NextIntlClientProvider>
  );
}

function pick(kind: string) {
  fireEvent.click(screen.getByRole("button", { name: kind }));
}

async function rowOf(name: string) {
  return within((await screen.findByText(name)).closest("article") as HTMLElement);
}

async function confirmIn() {
  fireEvent.click(within(await screen.findByRole("dialog")).getByRole("button", { name: t.confirmDelete.confirm }));
}

const posts = {
  items: [
    { id: POST, title: "İlk yazım", body: "gövde", createdAt: "2026-03-04T00:00:00Z", likeCount: 2, commentCount: 1 },
    { id: REPOST, title: "Paylaşılan", repostOf: POST, createdAt: "2026-03-03T00:00:00Z" }
  ]
};

beforeEach(() => {
  apiRequest.mockReset();
  document.cookie = "XSRF-TOKEN=csrf-test-value; path=/";
});

afterEach(() => {
  cleanup();
  document.cookie = "XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/";
});

describe("ProfileActivity", () => {
  it("varsayılan tür gönderilerdir; düzenleme bağlantısı yalnız kendi gönderisinde, seçili tür basılı görünür", async () => {
    serve({ [POSTS_PATH]: posts });
    renderIt();

    expect(await screen.findByRole("link", { name: "İlk yazım" })).toHaveAttribute("href", `/tr/topluluk/gonderi/${POST}`);
    expect(screen.getByRole("button", { name: t.kinds.posts })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: t.kinds.news })).toHaveAttribute("aria-pressed", "false");
    expect((await rowOf("İlk yazım")).getByRole("link", { name: t.edit })).toHaveAttribute(
      "href",
      `/tr/topluluk/gonderi/${POST}?edit=1`
    );
    const repost = await rowOf("Paylaşılan");
    expect(repost.getByText(t.badges.repost)).toBeInTheDocument();
    expect(repost.queryByRole("link", { name: t.edit })).not.toBeInTheDocument();
    expect(repost.getByRole("button", { name: t.delete })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: t.all.posts })).toHaveAttribute("href", "/tr/profil?tab=posts");
  });

  it("tür değişince yalnız o türün ucu okunur; boş türde başlangıç bağlantısı çıkar", async () => {
    serve({ [POSTS_PATH]: posts, [NEWS_PATH]: { items: [] } });
    renderIt();
    await screen.findByRole("link", { name: "İlk yazım" });

    pick(t.kinds.news);
    expect(await screen.findByText(t.empty.news)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: t.start.news })).toHaveAttribute("href", "/tr/topluluk/haberler/paylas");
    expect(calls("GET", NEWS_PATH)).toHaveLength(1);
    expect(calls("GET", REVIEWS_PATH)).toHaveLength(0);
  });

  it("haberde yayındaki başlık bağlantıdır; kaldırılan haber düzenlenemez ve silinemez", async () => {
    serve({
      [POSTS_PATH]: posts,
      [NEWS_PATH]: {
        items: [
          { id: NEWS, title: "Yama notları", summary: "özet", status: "PUBLISHED", createdAt: "2026-03-01T00:00:00Z" },
          { id: REMOVED_NEWS, title: "Kaldırılan", status: "REMOVED", createdAt: "2026-02-01T00:00:00Z" },
          { id: "bozuk", title: "Geçersiz", status: "PUBLISHED" }
        ]
      }
    });
    renderIt();
    pick(t.kinds.news);

    expect(await screen.findByRole("link", { name: "Yama notları" })).toHaveAttribute("href", `/tr/topluluk/haberler/${NEWS}`);
    const published = await rowOf("Yama notları");
    expect(published.getByRole("link", { name: t.edit })).toHaveAttribute("href", `/tr/topluluk/haberler/duzenle/${NEWS}`);
    const removed = await rowOf("Kaldırılan");
    expect(screen.queryByRole("link", { name: "Kaldırılan" })).not.toBeInTheDocument();
    expect(removed.getByText(t.badges.removed)).toBeInTheDocument();
    expect(removed.queryByRole("link", { name: t.edit })).not.toBeInTheDocument();
    expect(removed.queryByRole("button", { name: t.delete })).not.toBeInTheDocument();
    expect(screen.queryByText("Geçersiz")).not.toBeInTheDocument();
  });

  it("inceleme onayla CSRF başlığı ve sürümle silinir, liste yeniden okunur", async () => {
    let reviewItems = [
      { id: REVIEW, gameId: GAME, body: "Harika oyun", status: "VISIBLE", version: 4, createdAt: "2026-03-01T00:00:00Z" }
    ];
    const deletePath = `/api/v1/review/reviews/${REVIEW}?version=4`;
    serve({
      [POSTS_PATH]: posts,
      [CSRF_PATH]: undefined,
      [REVIEWS_PATH]: () => ({ items: reviewItems, totalElements: reviewItems.length }),
      [`DELETE ${deletePath}`]: () => {
        reviewItems = [];
        return undefined;
      }
    });
    renderIt();
    pick(t.kinds.reviews);

    const row = await rowOf("Harika oyun");
    expect(screen.getByText("Toplam 1")).toBeInTheDocument();
    expect(row.getByRole("link", { name: t.edit })).toHaveAttribute("href", `/tr/incelemeler/oyun/${GAME}/yaz`);
    fireEvent.click(row.getByRole("button", { name: t.delete }));
    expect(within(await screen.findByRole("dialog")).getByText(t.confirmDelete.title)).toBeInTheDocument();
    await confirmIn();

    expect(await screen.findByRole("status")).toHaveTextContent(t.deleted);
    expect(await screen.findByText(t.empty.reviews)).toBeInTheDocument();
    const [deleteCall] = calls("DELETE", deletePath);
    expect((deleteCall?.[1] as Init).headers?.[CSRF_HEADER]).toBe("csrf-test-value");
    expect(calls("GET", REVIEWS_PATH)).toHaveLength(2);
  });

  it("vazgeçilen silmede istek gitmez", async () => {
    serve({ [POSTS_PATH]: posts });
    renderIt();
    fireEvent.click((await rowOf("İlk yazım")).getByRole("button", { name: t.delete }));
    fireEvent.click(within(await screen.findByRole("dialog")).getByRole("button", { name: t.confirmDelete.cancel }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(calls("DELETE", `/api/v1/community/posts/${POST}`)).toHaveLength(0);
  });

  it("moderasyon ya da çakışma (409) ayrı uyarıyla, beklenmeyen hata genel uyarıyla bildirilir", async () => {
    let status = 409;
    serve({
      [POSTS_PATH]: posts,
      [`DELETE /api/v1/community/posts/${POST}`]: () => {
        throw new ApiHttpError(status, {});
      }
    });
    renderIt();

    fireEvent.click((await rowOf("İlk yazım")).getByRole("button", { name: t.delete }));
    await confirmIn();
    expect(await screen.findByRole("alert")).toHaveTextContent(t.deleteBlocked);
    expect(screen.getByRole("link", { name: "İlk yazım" })).toBeInTheDocument();

    status = 500;
    fireEvent.click((await rowOf("İlk yazım")).getByRole("button", { name: t.delete }));
    await confirmIn();
    expect(await screen.findByText(t.deleteFailed)).toHaveAttribute("role", "alert");
  });

  it("arşivlenmiş incelemede işlem yok, gizlenen incelemede yalnız silme var", async () => {
    serve({
      [POSTS_PATH]: posts,
      [REVIEWS_PATH]: {
        items: [
          { id: ARCHIVED_REVIEW, gameId: GAME, body: "Eski görüş", status: "ARCHIVED", version: 1 },
          { id: REVIEW, gameId: GAME, body: "Gizli görüş", status: "HIDDEN", version: 2 }
        ],
        totalElements: 2
      }
    });
    renderIt();
    pick(t.kinds.reviews);

    const archived = await rowOf("Eski görüş");
    expect(archived.getByText(t.badges.archived)).toBeInTheDocument();
    expect(archived.queryByRole("button", { name: t.delete })).not.toBeInTheDocument();
    expect(archived.queryByRole("link", { name: t.edit })).not.toBeInTheDocument();
    const hidden = await rowOf("Gizli görüş");
    expect(hidden.getByText(t.badges.hidden)).toBeInTheDocument();
    expect(hidden.queryByRole("link", { name: t.edit })).not.toBeInTheDocument();
    expect(hidden.getByRole("button", { name: t.delete })).toBeInTheDocument();
  });

  it("donanım yorumları en yeni önce, silinenler atlanır ve puan gösterilir", async () => {
    serve({
      [POSTS_PATH]: posts,
      [HARDWARE_PATH]: {
        items: [
          { id: REVIEW, productId: PRODUCT, body: "Eski yorum", rating: 3, status: "VISIBLE" },
          { id: ARCHIVED_REVIEW, productId: PRODUCT, body: "Silinen", status: "DELETED" },
          { id: NEWS, productId: PRODUCT, body: "Yeni yorum", rating: 5, status: "VISIBLE" }
        ],
        totalElements: 2
      }
    });
    renderIt();
    pick(t.kinds.hardwareReviews);

    const links = await screen.findAllByRole("link", { name: /yorum$/ });
    expect(links.map((link) => link.textContent)).toEqual(["Yeni yorum", "Eski yorum"]);
    expect(links[0]).toHaveAttribute("href", `/tr/donanimlar/${PRODUCT}`);
    expect(screen.queryByText("Silinen")).not.toBeInTheDocument();
    expect((await rowOf("Yeni yorum")).getByText("Puan: 5/5")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: t.delete })).not.toBeInTheDocument();
  });

  it("açık ilan düzenlenebilir, kapanan ilan yalnız durumunu gösterir", async () => {
    serve({
      [POSTS_PATH]: posts,
      [LISTINGS_PATH]: {
        items: [
          { id: LISTING, gameTitle: "Açık ilan", status: "OPEN" },
          { id: NEWS, gameTitle: "Kapalı ilan", status: "CLOSED" }
        ]
      }
    });
    renderIt();
    pick(t.kinds.listings);

    const open = await rowOf("Açık ilan");
    expect(open.getByRole("link", { name: t.edit })).toHaveAttribute("href", `/tr/takim-bul/${LISTING}/duzenle`);
    const closed = await rowOf("Kapalı ilan");
    expect(closed.getByText(t.badges.closed)).toBeInTheDocument();
    expect(closed.queryByRole("link", { name: t.edit })).not.toBeInTheDocument();
  });

  it("katılım etkinliğe bağlanır; iptal edilen katılım işaretlenir", async () => {
    serve({
      [POSTS_PATH]: posts,
      [EVENTS_PATH]: {
        items: [
          {
            participationId: PARTICIPATION,
            status: "CANCELLED_BY_USER",
            event: { id: EVENT, title: "Turnuva", startsAt: "2026-04-01T18:00:00Z", status: "PUBLISHED" }
          }
        ],
        totalItems: 1
      }
    });
    renderIt();
    pick(t.kinds.events);

    expect(await screen.findByRole("link", { name: "Turnuva" })).toHaveAttribute("href", `/tr/etkinlikler/${EVENT}`);
    expect((await rowOf("Turnuva")).getByText(t.badges.cancelled)).toBeInTheDocument();
  });

  it("bir türün servisi hata verirse yalnız o tür hata gösterir", async () => {
    serve({ [POSTS_PATH]: posts });
    renderIt();
    await screen.findByRole("link", { name: "İlk yazım" });

    pick(t.kinds.listings);
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    pick(t.kinds.posts);
    expect(await screen.findByRole("link", { name: "İlk yazım" })).toBeInTheDocument();
  });
});
