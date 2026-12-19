import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { ovalControlSize } from "@/shared/components/ui/styles";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ExperienceShare, parseDraft } from "./experience-share";

const { experiencePreview, publishExperience, searchGames } = vi.hoisted(() => ({ experiencePreview: vi.fn(), publishExperience: vi.fn(), searchGames: vi.fn() }));
vi.mock("../services/performance-api", () => ({ performanceApi: { experiencePreview, publishExperience, searchGames } }));
vi.mock("./use-computers", () => ({ useComputers: () => ({ computers: [{ id: "c1", name: "Masaüstüm" }], loading: false, error: undefined, retry: vi.fn() }) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({ Link: ({ href, children }: { href: string; children: React.ReactNode }) => <a href={String(href)}>{children}</a> }));

const valid = { resolution: " 1920X1080 ", preset: "HIGH" as const, fps: "87,5", note: "  " };

describe("experience draft parsing", () => {
  it("normalizes valid values and leaves an empty note out", () => {
    expect(parseDraft(valid)).toEqual({ values: { resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 87.5 } });
  });
  it("rejects malformed resolution, missing preset and out-of-range FPS", () => {
    expect(parseDraft({ ...valid, resolution: "full hd" })).toEqual({ invalid: "resolution" });
    expect(parseDraft({ ...valid, preset: "" })).toEqual({ invalid: "preset" });
    expect(parseDraft({ ...valid, fps: "" })).toEqual({ invalid: "fps" });
    expect(parseDraft({ ...valid, fps: "0" })).toEqual({ invalid: "fps" });
    expect(parseDraft({ ...valid, fps: "1001" })).toEqual({ invalid: "fps" });
  });
});

describe("share form", () => {
  const onClose = vi.fn();
  const onPublished = vi.fn();
  const setup = () => render(<NextIntlClientProvider locale="tr" messages={tr}><ExperienceShare accountId="a1" onClose={onClose} onPublished={onPublished} /></NextIntlClientProvider>);
  beforeEach(() => {
    vi.resetAllMocks();
    experiencePreview.mockResolvedValue({ hardware: { cpuName: "Ryzen 5 5600", gpuName: "RTX 3060", ramGb: 16 }, publishable: true });
    searchGames.mockResolvedValue([{ gameId: "g1", title: "Test Oyunu" }]);
  });

  it("yinelenen başlık ve uzun açıklama yok; sr-only başlık bölümü adlandırır", () => {
    setup();
    const heading = screen.getByRole("heading", { name: tr.Performance.experiences.shareTitle });
    expect(heading).toHaveClass("sr-only");
    expect(screen.getByRole("region", { name: tr.Performance.experiences.shareTitle })).toBeInTheDocument();
    expect(screen.queryByText(/Masaüstü uygulaması gerek/)).toBeNull();
  });

  it("tek satırlık alanlar 40px oval standardında, Yayımla Hardware birincil, Vazgeç ikincil düğmedir", () => {
    setup();
    for (const name of ["Çözünürlük", "Ortalama FPS"]) {
      const field = screen.getByRole("textbox", { name });
      expect(field.className).toContain(ovalControlSize.md);
      expect(field.className).toContain("rounded-xl");
    }
    expect(screen.getByRole("searchbox", { name: "Oyun" }).className).toContain(ovalControlSize.md);
    const note = screen.getByRole("textbox", { name: "Kısa not (isteğe bağlı)" });
    expect(note.tagName).toBe("TEXTAREA");
    expect(note.className).not.toContain(ovalControlSize.md);
    expect(screen.getByRole("button", { name: "Yayımla" }).className).toBe(ovalButtonClass({ variant: "primary" }));
    expect(screen.getByRole("button", { name: "Vazgeç" }).className).toBe(ovalButtonClass({ variant: "secondary" }));
  });

  it("rıza metni profil adını anar; bilgisayar seçimi değişince rıza sıfırlanır; donanım özeti bilgisayar adını paylaşmaz", async () => {
    setup();
    fireEvent.click(screen.getByRole("combobox", { name: "Bilgisayarım" }));
    fireEvent.click(await screen.findByRole("option", { name: "Masaüstüm" }));
    expect(await screen.findByText(/Yalnızca işlemci, ekran kartı ve RAM yayımlanır\. Bilgisayar adın paylaşılmaz\. Deneyimin profil adın ve avatarınla gösterilir\./)).toBeInTheDocument();
    const consent = screen.getByRole("checkbox", { name: /donanım özetinin, girdiğim değerlerin ve profil adımın/ });
    fireEvent.click(consent);
    expect(consent).toBeChecked();
    fireEvent.click(screen.getByRole("combobox", { name: "Bilgisayarım" }));
    fireEvent.click(screen.getByRole("option", { name: "Bilgisayar seç" }));
    await waitFor(() => expect(screen.getByRole("checkbox", { name: /profil adımın/ })).not.toBeChecked());
    expect(screen.getByRole("button", { name: "Yayımla" })).toBeDisabled();
  });

  it("Vazgeç formu kapatır", () => {
    setup();
    fireEvent.click(screen.getByRole("button", { name: "Vazgeç" }));
    expect(onClose).toHaveBeenCalledTimes(1);
  });
});
