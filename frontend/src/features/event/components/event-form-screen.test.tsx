import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import { EventFormScreen } from "./event-form-screen";

const viewer: Viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", canCreate: true, isStaff: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams() }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => "/events/new",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/event-api", async (importOriginal) => ({
  isUuid: (await importOriginal<typeof import("../services/event-api")>()).isUuid,
  createEvent: vi.fn(),
  updateEvent: vi.fn(),
  fetchEvent: vi.fn(),
  fetchGameCards: vi.fn().mockResolvedValue([]),
  searchGames: vi.fn().mockResolvedValue([])
}));

function renderCreate() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <EventFormScreen mode="create" />
    </NextIntlClientProvider>
  );
}

describe("EventFormScreen oluşturma ekranı", () => {
  it("başlığın altında açıklama yerine, diğer sayfalardaki kırmızı geri bağlantısıyla aynı Etkinliklere dön bağlantısı vardır", () => {
    renderCreate();
    const heading = screen.getByRole("heading", { level: 1, name: "Etkinlik oluştur" });
    expect(heading.parentElement?.querySelector("p")).toBeNull();
    const back = screen.getByRole("link", { name: "Etkinliklere dön" });
    expect(back.getAttribute("href")).toBe("/events");
    expect(heading.compareDocumentPosition(back) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    for (const name of ["text-brand-text", "hover:underline", "underline-offset-4", "gap-2", "min-h-11"]) expect(back.className).toContain(name);
  });

  it("kontenjan alanı platform seçimiyle aynı oval kontroldür ve altında yardımcı metin yoktur", () => {
    renderCreate();
    const capacity = screen.getByRole("textbox", { name: "Kontenjan (isteğe bağlı)" });
    expect(capacity.getAttribute("placeholder")).toBe("Sınırsız");
    expect(capacity.className).toContain("rounded-xl");
    expect(capacity.className).toContain("h-10");
    expect(capacity.hasAttribute("aria-describedby")).toBe(false);
    expect(screen.queryByText(/Boş bırakırsan sınırsız olur/)).toBeNull();
  });
});
