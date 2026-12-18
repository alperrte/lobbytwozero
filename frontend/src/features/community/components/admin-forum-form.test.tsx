import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { AdminForumCreateForm } from "./admin-forum-form";

vi.mock("../services/community-api", () => ({
  createForum: vi.fn(),
  fetchForums: vi.fn(),
  fetchGameCards: vi.fn().mockResolvedValue([]),
  searchGames: vi.fn().mockResolvedValue([])
}));

describe("AdminForumCreateForm", () => {
  it("NextIntlClientProvider olmayan yönetim panelinde Community metinleriyle açılır", async () => {
    // Sağlayıcı yok: yönetim paneli kökü gibi. Eskiden `useTranslations` burada hata fırlatıp sayfayı düşürüyordu.
    render(<AdminForumCreateForm onCancel={() => {}} onCreated={() => {}} />);
    expect(screen.getByRole("status")).toHaveTextContent("Form yükleniyor");
    const title = await screen.findByLabelText("Başlık");
    const game = screen.getByLabelText("Oyun");
    // Oyun arama en üstte; adres kısaltması (slug) alanı yok (sunucu üretir).
    expect(game.compareDocumentPosition(title) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.queryByLabelText(/slug/i)).toBeNull();
    expect(screen.getByRole("button", { name: "Forumu oluştur" })).toBeInTheDocument();
  });
});
