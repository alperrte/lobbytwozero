import { render, screen, waitFor, fireEvent } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Category, ComparisonInsights, Product } from "../types/hardware";
import { ComparisonScreen, parseComparisonIds } from "./comparison-screen";

const uid = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
const replace = vi.fn();
let query = "";
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(query) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  usePathname: () => "/hardware/compare",
  useRouter: () => ({ push: vi.fn(), replace }),
  Link: ({ children }: { children: React.ReactNode }) => <a href="#">{children}</a>
}));
vi.mock("./comparison-provider", () => ({
  MAX_COMPARISON: 4,
  useComparison: () => ({ products: [], toggle: vi.fn(), clear: vi.fn() })
}));
const catalog: Record<string, Product> = {};
const add = (n: number, category: Category = "CPU") => {
  catalog[uid(n)] = { id: uid(n), category, model: `Model ${n}`, brands: [], specifications: { capacityGb: null, clockMhz: null, coreCount: null, powerWatts: null, memoryType: null, socket: null, interfaceType: null, formFactor: null }, status: "ACTIVE", version: 1 } as Product;
};
const product = vi.fn((id: string) => Promise.resolve(catalog[id]));
const insights = vi.fn((ids: string[]): Promise<ComparisonInsights> => Promise.resolve({ category: "CPU", productIds: ids, overall: "INSUFFICIENT_DATA", criteria: [] }));
vi.mock("../services/hardware-api", () => ({ hardwareApi: { product: (id: string) => product(id), comparisonInsights: (ids: string[]) => insights(ids) } }));

const show = () => render(<NextIntlClientProvider locale="tr" messages={tr}><ComparisonScreen /></NextIntlClientProvider>);

describe("parseComparisonIds", () => {
  it("geçersiz ve tekrar eden kimlikleri atar, en çok dört tutar", () => {
    const raw = [uid(1), "x", uid(2), uid(1), uid(3), uid(4), uid(5)].join(",");
    expect(parseComparisonIds(raw)).toEqual([uid(1), uid(2), uid(3), uid(4)]);
    expect(parseComparisonIds(null)).toEqual([]);
  });
});

describe("ComparisonScreen", () => {
  beforeEach(() => { product.mockClear(); insights.mockClear(); replace.mockClear(); [1, 2, 3].forEach((n) => add(n)); add(9, "GPU"); });

  it("iki üründen azsa istek atmadan yönlendirici mesaj gösterir", () => {
    query = `ids=${uid(1)}`;
    show();
    expect(screen.getByText("Karşılaştırmak için ürün seç")).toBeInTheDocument();
    expect(product).not.toHaveBeenCalled();
  });
  it("URL'deki her kimlik için ürünü yükler ve üç sütunlu tablo gösterir", async () => {
    query = `ids=${uid(1)},${uid(2)},${uid(3)}`;
    show();
    await waitFor(() => expect(screen.getByTestId("comparison-view")).toBeInTheDocument());
    expect(product).toHaveBeenCalledTimes(3);
    expect(screen.getAllByRole("columnheader")).toHaveLength(4);
  });
  it("farklı kategorileri tabloya koymaz, uyarı gösterir", async () => {
    query = `ids=${uid(1)},${uid(9)}`;
    show();
    await waitFor(() => expect(screen.getByText("Ürünler farklı kategorilerde")).toBeInTheDocument());
    expect(screen.queryByTestId("comparison-view")).not.toBeInTheDocument();
  });
  it("ürünü çıkarınca kalan kimliklerle URL'yi günceller", async () => {
    query = `ids=${uid(1)},${uid(2)},${uid(3)}`;
    show();
    await waitFor(() => expect(screen.getByTestId("comparison-view")).toBeInTheDocument());
    fireEvent.click(screen.getByRole("button", { name: /Model 2 .*karşılaştırmadan çıkar/ }));
    expect(replace).toHaveBeenCalledWith({ pathname: "/hardware/compare", query: { ids: `${uid(1)},${uid(3)}` } }, { scroll: false });
  });

  it("görünür sayfa başlığı yoktur; başlık ekran okuyucu içindir ve Kataloğa dön bağlantısı kendi satırındadır", async () => {
    query = `ids=${uid(1)},${uid(2)}`;
    show();
    await waitFor(() => expect(screen.getByTestId("comparison-view")).toBeInTheDocument());
    const heading = screen.getByRole("heading", { level: 1, name: "Donanım karşılaştırma" });
    expect(heading).toHaveClass("sr-only");
    expect(screen.getByRole("link", { name: "Kataloğa dön" })).toBeInTheDocument();
  });
  it("aynı ürün kimlikleriyle ölçüt notlarını ister ve tablonun üstünde gösterir", async () => {
    query = `ids=${uid(1)},${uid(2)}`;
    insights.mockResolvedValueOnce({ category: "CPU", productIds: [uid(1), uid(2)], overall: "NO_SINGLE_WINNER", criteria: [
      { criterion: "coreCount", unit: null, preference: "HIGHER", status: "LEADER", leaderProductIds: [uid(2)], missingProductIds: [], values: [{ productId: uid(1), number: 6, text: null }, { productId: uid(2), number: 8, text: null }] }
    ] });
    show();
    await waitFor(() => expect(screen.getByTestId("comparison-insights")).toBeInTheDocument());
    expect(insights).toHaveBeenCalledWith([uid(1), uid(2)]);
    expect(screen.getByText("Kayıtlı çekirdek sayısı değeri daha yüksek: Model 2 (8)")).toBeInTheDocument();
    const view = screen.getByTestId("comparison-view");
    expect(screen.getByTestId("comparison-insights").compareDocumentPosition(view) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
  it("anonim kullanıcıda (401) yalnız kısa giriş ipucu görünür ve tablo etkilenmez", async () => {
    query = `ids=${uid(1)},${uid(2)}`;
    const { ApiHttpError } = await import("@/shared/lib/api/client");
    insights.mockRejectedValueOnce(new ApiHttpError(401));
    show();
    await waitFor(() => expect(screen.getByTestId("insights-signin")).toBeInTheDocument());
    expect(screen.getByTestId("comparison-view")).toBeInTheDocument();
  });
  it("öneri isteği başarısız olursa sakin hata satırı gösterir, başarı iddia etmez", async () => {
    query = `ids=${uid(1)},${uid(2)}`;
    insights.mockRejectedValueOnce(new Error("network"));
    show();
    await waitFor(() => expect(screen.getByTestId("insights-error")).toBeInTheDocument());
    expect(screen.queryByTestId("comparison-insights")).not.toBeInTheDocument();
  });
});
