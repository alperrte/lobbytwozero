import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { SimilarPlayersScreen } from "./similar-players-screen";

vi.mock("./people-suggestions", () => ({
  PeopleSuggestions: ({ kind, filters }: { kind: string; filters: Record<string, unknown> }) => <p data-testid="liste">{kind}:{JSON.stringify(filters)}</p>
}));

const rec = tr.Recommendation;

function renderScreen() {
  render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul"><SimilarPlayersScreen /></NextIntlClientProvider>);
}

describe("SimilarPlayersScreen", () => {
  it("filtre paneli kapalı başlar; arama kutusu ve görünüm seçici yoktur", () => {
    renderScreen();
    const toggle = screen.getByRole("button", { name: rec.filters.toolbar });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    expect(screen.getByTestId("liste")).toHaveTextContent("SIMILAR_PLAYERS");
  });

  it("Filtreler düğmesi paneli açar; tür ve platform etiketli seçicilerdir ve seçim sayıyı artırır", () => {
    renderScreen();
    const toggle = screen.getByRole("button", { name: rec.filters.toolbar });
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    const panel = document.getElementById(toggle.getAttribute("aria-controls") as string) as HTMLElement;
    fireEvent.click(within(panel).getByRole("combobox", { name: rec.filters.genre }));
    const options = screen.getAllByRole("option");
    expect(options.length).toBeGreaterThan(1);
    fireEvent.click(options[1]);
    expect(screen.getByRole("button", { name: new RegExp(`^${rec.filters.toolbar}\\s*1$`) })).toBeInTheDocument();
    expect(screen.getByTestId("liste").textContent).toContain('"genre"');
    expect(within(panel).getByRole("combobox", { name: rec.social.players.platformFilter })).toBeInTheDocument();
  });
});
