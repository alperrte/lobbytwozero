import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { MyExperiences } from "./my-experiences";

const { myExperiences, unpublishExperience, deleteExperience } = vi.hoisted(() => ({ myExperiences: vi.fn(), unpublishExperience: vi.fn(), deleteExperience: vi.fn() }));
vi.mock("../services/performance-api", () => ({ performanceApi: { myExperiences, unpublishExperience, deleteExperience, updateExperience: vi.fn(), republishExperience: vi.fn() } }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, className }: { href: string | { pathname: string; params?: { gameId: string } }; children: React.ReactNode; className?: string }) =>
    <a className={className} href={typeof href === "string" ? href : href.pathname.replace("[gameId]", href.params?.gameId ?? "")}>{children}</a>
}));

const gameId = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66";
const mine = (id: string, status: "PUBLISHED" | "UNPUBLISHED") => ({
  id, version: 1, gameId, gameTitle: "Fixture Oyun", status, hardware: { cpuName: "Ryzen 5 5600", gpuName: "RTX 3060", ramGb: 16 },
  resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 75, note: "Test notu", createdAt: "2026-11-30T10:00:00Z", updatedAt: "2026-12-02T10:00:00Z",
  publishedAt: status === "PUBLISHED" ? "2026-12-01T10:00:00Z" : null
});
const setup = () => render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="UTC"><MyExperiences accountId="a1" /></NextIntlClientProvider>);

describe("Profil > Performans Değerlendirmelerim", () => {
  beforeEach(() => vi.resetAllMocks());

  it("kartlar oyuna bağlanır, durum, değerler ve tarihleri gösterir; Hardware düğme sistemini kullanır", async () => {
    myExperiences.mockResolvedValue([mine("e1", "PUBLISHED"), mine("e2", "UNPUBLISHED")]);
    setup();
    expect(await screen.findByRole("heading", { name: "Performans Değerlendirmelerim", level: 2 })).toBeInTheDocument();
    const [published, hidden] = await screen.findAllByTestId("my-experience");
    expect(within(published).getByRole("link", { name: "Fixture Oyun" })).toHaveAttribute("href", `/games/${gameId}`);
    expect(published).toHaveTextContent("75 FPS");
    expect(published).toHaveTextContent("1920x1080");
    expect(published).toHaveTextContent("Test notu");
    expect(published).toHaveTextContent(/Yayımlandı: 1 Ara 2026/);
    expect(published).toHaveTextContent(/Güncellendi: 2 Ara 2026/);
    expect(within(published).getByRole("button", { name: "Yayından kaldır" })).toBeInTheDocument();
    expect(within(hidden).getByRole("button", { name: "Yeniden yayımla" })).toBeInTheDocument();
    expect(hidden).toHaveTextContent(/Kaydedildi: 30 Kas 2026/);
    expect(within(published).getByRole("button", { name: "Düzenle" }).className).toBe(ovalButtonClass({ variant: "secondary" }));
    expect(within(published).getByRole("button", { name: "Sil" }).className).toBe(ovalButtonClass({ variant: "destructive" }));
  });

  it("yayından kaldırma isteği gönderir ve listeyi yeniler", async () => {
    myExperiences.mockResolvedValueOnce([mine("e1", "PUBLISHED")]).mockResolvedValue([mine("e1", "UNPUBLISHED")]);
    unpublishExperience.mockResolvedValue({});
    setup();
    fireEvent.click(await screen.findByRole("button", { name: "Yayından kaldır" }));
    await waitFor(() => expect(unpublishExperience).toHaveBeenCalledWith("e1", expect.any(AbortSignal)));
    expect(await screen.findByRole("button", { name: "Yeniden yayımla" })).toBeInTheDocument();
  });

  it("silme onay penceresi açar; vazgeçince istek gönderilmez", async () => {
    myExperiences.mockResolvedValue([mine("e1", "PUBLISHED")]);
    setup();
    fireEvent.click(await screen.findByRole("button", { name: "Sil" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    expect(deleteExperience).not.toHaveBeenCalled();
  });

  it("boş durum dürüst metin ve paylaşım bağlantısı gösterir", async () => {
    myExperiences.mockResolvedValue([]);
    setup();
    expect(await screen.findByText(tr.Performance.experiences.mineEmpty)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: tr.Performance.experiences.mineEmptyAction })).toHaveAttribute("href", "/performance/dashboard");
  });

  it("hata durumunda tekrar deneme sunar", async () => {
    myExperiences.mockRejectedValue(new Error("boom"));
    setup();
    expect(await screen.findByRole("alert")).toBeInTheDocument();
  });
});
