import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/event-api";
import type { EventDetail } from "../types/event.types";
import { EventDetailScreen } from "./event-detail-screen";

const ME = "11111111-1111-4111-8111-111111111111";
const ORG = "22222222-2222-4222-8222-222222222222";
const ID = "33333333-3333-4333-8333-333333333333";
let viewer: Viewer = { status: "authenticated", accountId: ME, canCreate: true, isStaff: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => "/events/x",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/event-api", () => ({
  fetchEvent: vi.fn(),
  joinEvent: vi.fn(),
  leaveEvent: vi.fn(),
  cancelEvent: vi.fn(),
  fetchParticipants: vi.fn().mockResolvedValue({ items: [], page: 0, totalItems: 0, hasNext: false }),
  fetchPoll: vi.fn(),
  savePoll: vi.fn(),
  votePoll: vi.fn(),
  fetchUserCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const HOUR = 3600_000;
function event(patch: Partial<EventDetail> = {}): EventDetail {
  return {
    id: ID,
    organizerId: ORG,
    type: "GAME_NIGHT",
    gameId: null,
    platforms: ["PC"],
    title: "Cuma oyun gecesi",
    description: "Herkes davetli.",
    startsAt: new Date(Date.now() + 24 * HOUR).toISOString(),
    endsAt: new Date(Date.now() + 27 * HOUR).toISOString(),
    status: "PLANNED",
    createdAt: "2026-12-01T00:00:00Z",
    updatedAt: "2026-12-01T00:00:00Z",
    capacity: 10,
    participantCount: 3,
    remainingCapacity: 7,
    viewerParticipation: null,
    joinable: true,
    ...patch
  };
}

function renderScreen() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <EventDetailScreen eventId={ID} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  viewer = { status: "authenticated", accountId: ME, canCreate: true, isStaff: false };
  HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) {
    this.setAttribute("open", "");
  };
  HTMLDialogElement.prototype.close ??= function close(this: HTMLDialogElement) {
    this.removeAttribute("open");
  };
});

describe("EventDetailScreen", () => {
  it("misafire etkinlik yerine giriş çağrısı gösterir ve istek atmaz", () => {
    viewer = { status: "guest", accountId: null, canCreate: false, isStaff: false };
    renderScreen();
    expect(screen.getByRole("heading", { level: 1, name: "Etkinlikler için giriş yap" })).toBeInTheDocument();
    expect(api.fetchEvent).not.toHaveBeenCalled();
  });

  it("katılımı sunucu onaylayınca gösterir ve etkinliği yeniden okur", async () => {
    vi.mocked(api.fetchEvent).mockResolvedValueOnce(event()).mockResolvedValueOnce(event({ viewerParticipation: "ACTIVE", joinable: false, participantCount: 4, remainingCapacity: 6 }));
    vi.mocked(api.joinEvent).mockResolvedValue(undefined);
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: "Katıl" }));
    expect(await screen.findByText("Etkinliğe kaydoldun.")).toBeInTheDocument();
    expect(api.fetchEvent).toHaveBeenCalledTimes(2);
    expect(screen.getByText("Bu etkinliğe kayıtlısın.")).toBeInTheDocument();
    expect(screen.getByText("4 / 10 katılımcı")).toBeInTheDocument();
  });

  it("dolu etkinlikte reddi sunucu koduyla anlatır; başarı metni çıkmaz", async () => {
    vi.mocked(api.fetchEvent).mockResolvedValue(event());
    vi.mocked(api.joinEvent).mockRejectedValue(new ApiHttpError(409, { code: "EVENT_FULL" }));
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: "Katıl" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Kontenjan doldu.");
    expect(screen.queryByText("Etkinliğe kaydoldun.")).toBeNull();
  });

  it("`joinable` false ise katıl düğmesi yoktur ve neden yazılır", async () => {
    vi.mocked(api.fetchEvent).mockResolvedValue(event({ joinable: false, remainingCapacity: 0, participantCount: 10 }));
    renderScreen();
    expect(await screen.findByText("Kontenjan doldu.", { selector: "p" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Katıl" })).toBeNull();
  });

  it("kaydı iptal etmeden önce açık onay ister", async () => {
    vi.mocked(api.fetchEvent).mockResolvedValue(event({ viewerParticipation: "ACTIVE", joinable: false }));
    vi.mocked(api.leaveEvent).mockResolvedValue(undefined);
    renderScreen();
    fireEvent.click(await screen.findByRole("button", { name: "Kaydımı iptal et" }));
    expect(api.leaveEvent).not.toHaveBeenCalled();
    const dialog = screen.getByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydımı iptal et" }));
    await waitFor(() => expect(api.leaveEvent).toHaveBeenCalledTimes(1));
    expect(await screen.findByText("Kaydın iptal edildi.")).toBeInTheDocument();
  });

  it("düzenleyici katılamaz; düzenle ve iptal eylemlerini görür, iptal onaylı ve sunucu yanıtıyla günceller", async () => {
    viewer = { status: "authenticated", accountId: ORG, canCreate: true, isStaff: false };
    vi.mocked(api.fetchEvent).mockResolvedValue(event({ joinable: false }));
    vi.mocked(api.cancelEvent).mockResolvedValue(event({ status: "CANCELLED", joinable: false, participantCount: 0 }));
    renderScreen();
    expect(await screen.findByText("Bu etkinliğin düzenleyicisisin.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Katıl" })).toBeNull();
    expect(screen.getByRole("link", { name: "Etkinliği düzenle" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Etkinliği iptal et" }));
    const dialog = screen.getByRole("dialog");
    expect(dialog).toHaveTextContent("Katılımcılara bildirim gönderilmez.");
    fireEvent.click(within(dialog).getByRole("button", { name: "Etkinliği iptal et" }));
    expect(await screen.findByText("Etkinlik iptal edildi.", { selector: "span" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Etkinliği düzenle" })).toBeNull();
  });

  it("başka kullanıcıya düzenleyici eylemleri ve katılımcı listesi gösterilmez", async () => {
    vi.mocked(api.fetchEvent).mockResolvedValue(event());
    renderScreen();
    await screen.findByRole("heading", { level: 1, name: "Cuma oyun gecesi" });
    expect(screen.queryByRole("link", { name: "Etkinliği düzenle" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Etkinliği iptal et" })).toBeNull();
    expect(screen.getAllByText("Katılımcı listesini yalnız düzenleyici ve kayıtlı oyuncular görebilir.").length).toBeGreaterThan(0);
    expect(api.fetchParticipants).not.toHaveBeenCalled();
  });

  it("bulunamayan etkinlikte tek h1 ile dürüst boş durum gösterir", async () => {
    vi.mocked(api.fetchEvent).mockRejectedValue(new ApiHttpError(404));
    renderScreen();
    expect(await screen.findByRole("heading", { level: 1, name: "Etkinlik bulunamadı" })).toBeInTheDocument();
  });
});
