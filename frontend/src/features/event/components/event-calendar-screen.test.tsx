import { render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/event-api";
import type { EventSummary } from "../types/event.types";
import { EventCalendarScreen } from "./event-calendar-screen";

const viewer: Viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", canCreate: true, isStaff: false };
let search = "";

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(search) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => "/events/calendar",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/event-api", async (importOriginal) => ({
  isUuid: (await importOriginal<typeof import("../services/event-api")>()).isUuid,
  fetchCalendar: vi.fn(),
  fetchEvent: vi.fn(),
  joinEvent: vi.fn(),
  fetchUserCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

function event(id: string, title: string, viewerParticipation: EventSummary["viewerParticipation"]): EventSummary {
  return {
    id,
    organizerId: "22222222-2222-4222-8222-222222222222",
    type: "GAME_NIGHT",
    gameId: null,
    platforms: [],
    title,
    startsAt: "2026-12-22T10:00:00Z",
    endsAt: "2026-12-22T12:00:00Z",
    status: "PLANNED",
    capacity: null,
    participantCount: 1,
    remainingCapacity: null,
    viewerParticipation,
    joinable: viewerParticipation === null
  };
}

const registered = event("33333333-3333-4333-8333-333333333333", "Kayıtlı oyun gecesi", "ACTIVE");
const other = event("44444444-4444-4444-8444-444444444444", "Diğer oyun gecesi", null);

function renderScreen() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <EventCalendarScreen />
    </NextIntlClientProvider>
  );
}

/** Izgaradaki takvim parçası (seçilebilir düğme); ajanda paneli ve mobil liste aynı başlığı taşıdığından aria-pressed ile ayrılır. */
async function chip(title: RegExp) {
  const buttons = await screen.findAllByRole("button", { name: title });
  const found = buttons.find((button) => button.hasAttribute("aria-pressed"));
  expect(found).toBeDefined();
  return found as HTMLElement;
}

describe.each([
  ["ay", "month=2026-12"],
  ["hafta", "view=week&week=2026-12-21"]
])("EventCalendarScreen %s görünümü", (_name, query) => {
  beforeEach(() => {
    search = query;
    vi.mocked(api.fetchCalendar).mockResolvedValue({ from: "", to: "", items: [registered, other] });
  });

  it("lejant iki rengi yazıyla açıklar", async () => {
    renderScreen();
    const legend = await screen.findByRole("list", { name: "Takvim renkleri" });
    const items = within(legend).getAllByRole("listitem").map((item) => item.textContent);
    expect(items).toEqual(["Kayıtlı olduğun etkinlikler", "Kayıtlı olmadığın etkinlikler"]);
  });

  it("kayıtlı etkinlik yeşil ve metinle, kayıtsız etkinlik kırmızı parça olarak aynı kart yapısıyla çizilir", async () => {
    renderScreen();
    const mine = await chip(/Kayıtlı oyun gecesi/);
    const notMine = await chip(/Diğer oyun gecesi/);
    expect(mine.className).toContain("border-s-success");
    expect(mine.textContent).toContain("(kayıtlısın)");
    expect(notMine.className).toContain("border-s-primary");
    expect(notMine.textContent).not.toContain("(kayıtlısın)");
    for (const name of ["rounded-panel", "border-s-[3px]", "px-1.5", "py-1"]) {
      expect(mine.className).toContain(name);
      expect(notMine.className).toContain(name);
    }
  });
});

describe("EventCalendarScreen hafta görünümü gün kartları", () => {
  beforeEach(() => {
    search = "view=week&week=2026-12-21";
    vi.mocked(api.fetchCalendar).mockResolvedValue({ from: "", to: "", items: [registered] });
  });

  it("saat sütunu ve saat satırları yoktur; tek satırda yedi gün kutusu ve kartta başlangıç–bitiş saati vardır", async () => {
    renderScreen();
    const mine = await chip(/Kayıtlı oyun gecesi/);
    // Saatler çalışma ortamının saat dilimine göre yazılır; yalnız biçim doğrulanır.
    expect(mine.textContent).toMatch(/\d{2}:\d{2}–\u200b\d{2}:\d{2}/);
    expect(screen.queryAllByText(/^\d{2}:00$/)).toHaveLength(0);
    const table = screen.getByRole("table", { name: /haftalık etkinlik takvimi/ });
    expect(within(table).getAllByRole("columnheader")).toHaveLength(7);
    expect(within(table).getAllByRole("row")).toHaveLength(2);
    expect(within(table).getAllByRole("cell")).toHaveLength(7);
  });

  it("çok günlü etkinlik her gününde ayrı karttır: Başlangıç, Tüm gün, Bitiş", async () => {
    const fourDays = { ...event("55555555-5555-4555-8555-555555555555", "Dört günlük turnuva", null), startsAt: "2026-12-22T10:00:00Z", endsAt: "2026-12-25T12:00:00Z" };
    vi.mocked(api.fetchCalendar).mockResolvedValue({ from: "", to: "", items: [fourDays] });
    renderScreen();
    await screen.findAllByRole("button", { name: /Dört günlük turnuva/ });
    const chips = screen.getAllByRole("button", { name: /Dört günlük turnuva/ }).filter((button) => button.hasAttribute("aria-pressed"));
    expect(chips.map((button) => button.textContent?.replace(/\d{2}:\d{2}/g, "HH:MM"))).toEqual([
      "22 Aralık Salı, Başlangıç HH:MMDört günlük turnuva",
      "23 Aralık Çarşamba, Tüm günDört günlük turnuva",
      "24 Aralık Perşembe, Tüm günDört günlük turnuva",
      "25 Aralık Cuma, Bitiş HH:MMDört günlük turnuva"
    ]);
  });

  it("aynı gündeki kartlar başlangıç saatine göre alt alta dizilir", async () => {
    const late = { ...event("66666666-6666-4666-8666-666666666666", "Geç başlayan", null), startsAt: "2026-12-23T14:00:00Z", endsAt: "2026-12-23T15:00:00Z" };
    const early = { ...event("77777777-7777-4777-8777-777777777777", "Erken başlayan", null), startsAt: "2026-12-23T08:00:00Z", endsAt: "2026-12-23T09:00:00Z" };
    vi.mocked(api.fetchCalendar).mockResolvedValue({ from: "", to: "", items: [late, early] });
    renderScreen();
    const lateChip = await chip(/Geç başlayan/);
    const earlyChip = await chip(/Erken başlayan/);
    expect(lateChip.closest("td")).toBe(earlyChip.closest("td"));
    expect(earlyChip.compareDocumentPosition(lateChip) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it("gün numarası ay görünümündeki gibi başlıkta değil, gün kutusunun içindeki düğmededir", async () => {
    renderScreen();
    await chip(/Kayıtlı oyun gecesi/);
    const dayButton = screen.getAllByRole("button", { name: /22 Aralık Salı/ }).find((button) => button.textContent === "22");
    expect(dayButton?.getAttribute("aria-pressed")).toBe("false");
    expect(dayButton?.closest("td")).not.toBeNull();
  });
});
