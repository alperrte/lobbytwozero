import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { hardwareApi } from "../services/hardware-api";
import type { Review } from "../types/hardware";
import { MyHardwareReviews } from "./my-hardware-reviews";

vi.mock("next/navigation", () => ({ usePathname: () => "/profile", useSearchParams: () => new URLSearchParams() }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: string | { pathname: string; params?: Record<string, string> }; children: React.ReactNode }) => {
    const target = typeof href === "string" ? href : Object.entries(href.params ?? {}).reduce((path, [key, value]) => path.replace(`[${key}]`, value), href.pathname);
    return <a href={target} {...rest}>{children}</a>;
  }
}));
vi.mock("../services/hardware-api", () => ({
  MY_REVIEWS_PAGE_SIZE: 10,
  hardwareApi: { myReviews: vi.fn(), saveReview: vi.fn(), deleteReview: vi.fn() }
}));

const api = vi.mocked(hardwareApi);
const ME = "0b5d6f0e-1c2d-4e3f-8a9b-0c1d2e3f4a5b";
const wrap = () => render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul"><MyHardwareReviews /></NextIntlClientProvider>);

const first: Review = {
  id: "r1", productId: "p1", authorId: ME, body: "Sessiz ve serin çalışıyor.", rating: 4, status: "VISIBLE", version: 3, ownedByActor: true,
  createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-05T10:00:00Z",
  product: { productName: "RTX 5070", brandName: "Nvidia", category: "GPU" }
};
const second: Review = {
  id: "r2", productId: "p2", authorId: ME, body: "Fiyatına göre idare eder.", rating: 2.5, status: "VISIBLE", version: 1, ownedByActor: true,
  createdAt: "2026-10-01T10:00:00Z", updatedAt: "2026-10-01T10:00:00Z",
  product: { productName: "Markasız Model", brandName: null, category: "RAM" }
};
const page = (items: Review[], totalPages = 1, pageIndex = 0) => ({ items, page: pageIndex, size: 10, totalElements: items.length, totalPages });

describe("Profil > Donanım Değerlendirmelerim", () => {
  beforeEach(() => { vi.clearAllMocks(); });

  it("her değerlendirmede ürün adı, marka, kategori, puan, metin ve tarihleri gösterir; ürün sayfasına bağlar", async () => {
    api.myReviews.mockResolvedValue(page([first, second]));
    wrap();
    const card = (await screen.findByText(first.body)).closest("article") as HTMLElement;
    expect(within(card).getByRole("link", { name: "Nvidia RTX 5070" })).toHaveAttribute("href", "/hardware/p1");
    expect(within(card).getByText("Ekran kartı")).toBeInTheDocument();
    expect(within(card).getByText("4 / 5")).toBeInTheDocument();
    expect(within(card).getByText(/Yazıldı:/)).toBeInTheDocument();
    expect(within(card).getByText(/Güncellendi:/)).toBeInTheDocument();
    const other = screen.getByText(second.body).closest("article") as HTMLElement;
    expect(within(other).queryByText(/Güncellendi:/)).toBeNull();
    expect(within(other).getByText("Bellek")).toBeInTheDocument();
    expect(api.myReviews).toHaveBeenCalledWith(0, expect.anything());
  });

  it("Düzenle mevcut değerlendirmeyi formda açar; onaydan sonra sürümle kaydeder ve listeyi yeniler", async () => {
    api.myReviews.mockResolvedValue(page([first]));
    api.saveReview.mockResolvedValue(first);
    wrap();
    const card = (await screen.findByText(first.body)).closest("article") as HTMLElement;
    fireEvent.click(within(card).getByRole("button", { name: "Düzenle" }));
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "Güncel görüş" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(api.saveReview).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Emin misiniz?" })).getByRole("button", { name: "Evet, kaydet" }));
    await waitFor(() => expect(api.saveReview).toHaveBeenCalledWith("p1", { body: "Güncel görüş", rating: 4, reviewVersion: 3 }, "r1"));
    await waitFor(() => expect(api.myReviews).toHaveBeenCalledTimes(2));
  });

  it("Sil ortak onay penceresi ister; vazgeçince silmez, onaylayınca sürümle siler ve listeyi yeniler", async () => {
    api.myReviews.mockResolvedValue(page([first, second]));
    api.deleteReview.mockResolvedValue(undefined);
    wrap();
    const card = (await screen.findByText(first.body)).closest("article") as HTMLElement;
    fireEvent.click(within(card).getByRole("button", { name: "Sil" }));
    const dialog = screen.getByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Vazgeç" }));
    expect(api.deleteReview).not.toHaveBeenCalled();
    fireEvent.click(within(card).getByRole("button", { name: "Sil" }));
    fireEvent.click(screen.getByRole("button", { name: "Silmeyi onayla" }));
    await waitFor(() => expect(api.deleteReview).toHaveBeenCalledWith(expect.objectContaining({ id: "r1", version: 3 })));
    await waitFor(() => expect(api.myReviews).toHaveBeenCalledTimes(2));
  });

  it("yayından kaldırılmış değerlendirme düzenlenemez ama silinebilir", async () => {
    api.myReviews.mockResolvedValue(page([{ ...first, status: "HIDDEN" }]));
    wrap();
    const card = (await screen.findByText(first.body)).closest("article") as HTMLElement;
    expect(within(card).queryByRole("button", { name: "Düzenle" })).toBeNull();
    expect(within(card).getByRole("button", { name: "Sil" })).toBeInTheDocument();
  });

  it("değerlendirme yoksa dürüst boş durum gösterir", async () => {
    api.myReviews.mockResolvedValue(page([], 0));
    wrap();
    expect(await screen.findByText(tr.Hardware.myReviews.emptyTitle)).toBeInTheDocument();
    expect(screen.queryByRole("article")).toBeNull();
  });

  it("hata durumunda uyarı ve yeniden yükleme sunar; yeniden deneyince listeyi getirir", async () => {
    api.myReviews.mockRejectedValueOnce(new ApiHttpError(500, {})).mockResolvedValue(page([first]));
    wrap();
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Yeniden yükle" }));
    expect(await screen.findByText(first.body)).toBeInTheDocument();
  });

  it("oturum yoksa (401) giriş bağlantısı gösterir", async () => {
    api.myReviews.mockRejectedValue(new ApiHttpError(401, {}));
    wrap();
    expect(await screen.findByRole("link", { name: "Giriş yap" })).toBeInTheDocument();
  });

  it("birden çok sayfa varsa sayfalar arası geçer", async () => {
    api.myReviews.mockImplementation(async (requested: number) => requested === 0 ? page([first], 2, 0) : page([second], 2, 1));
    wrap();
    await screen.findByText(first.body);
    fireEvent.click(screen.getByRole("button", { name: "Sonraki" }));
    expect(await screen.findByText(second.body)).toBeInTheDocument();
    expect(api.myReviews).toHaveBeenLastCalledWith(1, expect.anything());
  });
});
