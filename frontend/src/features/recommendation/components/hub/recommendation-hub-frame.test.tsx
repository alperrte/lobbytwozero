import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { RecommendationHubFrame } from "./recommendation-hub-frame";

const gate = vi.hoisted(() => ({ granted: true }));

vi.mock("@/features/auth", () => ({ useRequireSession: () => undefined }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: string; children: ReactNode } & Record<string, unknown>) => <a {...rest} href={href}>{children}</a>
}));
vi.mock("./consent-gate", () => ({
  ConsentGate: ({ header, children }: { header: (granted: boolean) => ReactNode; children: ReactNode }) => <>{header(gate.granted)}{gate.granted ? children : null}</>
}));
vi.mock("../assistant/ltz-guide-drawer", () => ({
  LtzGuideDrawer: ({ onClose }: { onClose: () => void }) => <div role="dialog" aria-label="LTZ Rehber"><button type="button" onClick={onClose}>kapat</button></div>
}));

const rec = tr.Recommendation;

function renderFrame() {
  render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
    <RecommendationHubFrame section="games"><p>icerik</p></RecommendationHubFrame>
  </NextIntlClientProvider>);
}

describe("RecommendationHubFrame", () => {
  it("görünür sayfa başlığı yoktur; h1 yalnız ekran okuyucu içindir ve sekmeler ilk öğedir", () => {
    gate.granted = true;
    renderFrame();
    const h1 = screen.getByRole("heading", { level: 1, name: rec.sections.games.title });
    expect(h1).toHaveClass("sr-only");
    expect(screen.getByRole("navigation", { name: rec.nav.label })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: rec.nav.games })).toHaveAttribute("aria-current", "page");
  });

  it("rıza açıkken LTZ Rehber düğmesi görünür ve paneli açıp kapatır", () => {
    gate.granted = true;
    renderFrame();
    const opener = screen.getByRole("button", { name: rec.guide.open });
    expect(opener).toHaveAttribute("aria-haspopup", "dialog");
    fireEvent.click(opener);
    expect(screen.getByRole("dialog", { name: "LTZ Rehber" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "kapat" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("rıza yokken LTZ Rehber düğmesi gösterilmez", () => {
    gate.granted = false;
    renderFrame();
    expect(screen.queryByRole("button", { name: rec.guide.open })).not.toBeInTheDocument();
  });
});
