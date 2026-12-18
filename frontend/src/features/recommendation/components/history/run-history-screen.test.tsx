import { render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { RunHistoryScreen } from "./run-history-screen";

vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode } & Record<string, unknown>) =>
    <a {...rest} href={typeof href === "string" ? href : "/for-you/history/run"}>{children}</a>
}));
vi.mock("../../hooks/use-enrichment", () => ({
  useCatalogTerms: (kind: "GENRE" | "PLATFORM") => ({
    data: kind === "GENRE" ? [{ code: "rpg", nameTr: "Rol yapma", nameEn: "Role-playing", gameCount: 3 }] : [],
    failed: false,
    loading: false
  })
}));
vi.mock("../../hooks/use-runs", () => ({
  useRunHistory: () => ({
    items: [
      { runId: "filtered", algorithmVersion: "v", createdAt: "2026-12-01T10:00:00Z", genre: "rpg", platform: "pc", resultCount: 3 },
      { runId: "plain", algorithmVersion: "v", createdAt: "2026-11-30T10:00:00Z", genre: null, platform: null, resultCount: 2 }
    ],
    nextCursor: null,
    loading: false,
    loadingMore: false,
    error: undefined,
    moreError: undefined,
    reload: vi.fn(),
    loadMore: vi.fn()
  })
}));

describe("RunHistoryScreen", () => {
  it("filtreli çalışmada kullanılan filtreleri katalog adıyla gösterir; filtresiz satıra filtre metni eklemez", () => {
    render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul"><RunHistoryScreen /></NextIntlClientProvider>);
    const rows = screen.getAllByRole("listitem");
    expect(rows).toHaveLength(2);
    expect(rows[0]).toHaveTextContent("3 oyun · Filtreler: Rol yapma, pc");
    expect(rows[1]).toHaveTextContent("2 oyun");
    expect(rows[1]).not.toHaveTextContent("Filtreler");
  });
});
