import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { CatalogScreen } from "./catalog-screen";

let query = "category=GPU";
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(query) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  usePathname: () => "/hardware",
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  Link: ({ children }: { children: React.ReactNode }) => <a href="#">{children}</a>
}));
vi.mock("./comparison-provider", () => ({ useComparison: () => ({ products: [], toggle: vi.fn(), clear: vi.fn(), has: () => false }), MAX_COMPARISON: 4 }));
const products = vi.fn();
const filterOptions = vi.fn();
vi.mock("../services/hardware-api", () => ({ hardwareApi: { products: (...args: unknown[]) => products(...args), filterOptions: (...args: unknown[]) => filterOptions(...args) } }));

const show = () => render(<NextIntlClientProvider locale="tr" messages={tr}><CatalogScreen /></NextIntlClientProvider>);
const ready = () => waitFor(() => expect(screen.getByRole("combobox", { name: "Üretici" })).toBeEnabled());
const gpu = { brandId: [{ value: "b1", label: "ASUS", count: 1 }], gpuVendor: [{ value: "NVIDIA", label: "NVIDIA", count: 1 }], chipset: [], capacityGb: [] };

describe("CatalogScreen: araç çubuğu ve aşağı açılan filtre paneli", () => {
  beforeEach(() => {
    query = "category=GPU";
    products.mockReset().mockResolvedValue({ items: [], page: 0, size: 24, totalElements: 12, totalPages: 1 });
    filterOptions.mockReset().mockResolvedValue(gpu);
  });

  it("Filtreler düğmesi paneli açıp kapatır; panel çubuğun altında, tek parça ve aria ile bağlıdır", async () => {
    show();
    const toggle = screen.getByRole("button", { name: /Filtreler/ });
    const panel = document.getElementById("catalog-filter-panel")!;
    expect(toggle).toHaveAttribute("aria-controls", "catalog-filter-panel");
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(panel).toHaveAttribute("data-state", "closed");
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(panel).toHaveAttribute("data-state", "open");
    await ready();
    expect(screen.getAllByRole("button", { name: "Filtreleri uygula" })).toHaveLength(1);
    expect(document.querySelector("aside")).toBeNull();
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(toggle);
    expect(panel).toHaveAttribute("data-state", "closed");
    expect(screen.queryByRole("combobox", { name: "Üretici" })).toBeNull();
  });

  it("kapatıp yeniden açınca seçilen filtre değeri kaybolmaz", async () => {
    show();
    const toggle = screen.getByRole("button", { name: /Filtreler/ });
    fireEvent.click(toggle);
    await ready();
    fireEvent.click(screen.getByRole("combobox", { name: "Üretici" }));
    fireEvent.click(within(screen.getByRole("listbox")).getByRole("option", { name: "NVIDIA" }));
    fireEvent.keyDown(screen.getByRole("combobox", { name: "Üretici" }), { key: "Escape" });
    const values = () => Array.from(document.querySelectorAll<HTMLInputElement>("input[type=hidden][name=gpuVendor]")).map((input) => input.value);
    expect(values()).toEqual(["NVIDIA"]);
    fireEvent.click(toggle);
    fireEvent.click(toggle);
    expect(values()).toEqual(["NVIDIA"]);
  });

  it("görünür 'ürün bulundu' sayısı yoktur; sonuç sayısı yalnız sr-only polite durumda duyurulur", async () => {
    show();
    const status = await waitFor(() => {
      const node = screen.getAllByRole("status").find((item) => item.textContent === "12 ürün");
      expect(node).toBeDefined();
      return node!;
    });
    expect(status).toHaveClass("sr-only");
    expect(status).toHaveAttribute("aria-live", "polite");
    expect(screen.queryByText(/ürün bulundu/)).toBeNull();
  });

  it("araç çubuğu Filtreler düğmesini, aramayı ve görünüm seçiciyi tek satırda sunar", () => {
    show();
    const bar = screen.getByTestId("hardware-toolbar");
    expect(bar.querySelector("button[aria-controls=catalog-filter-panel]")).not.toBeNull();
    expect(screen.getByRole("searchbox", { name: "Model ara" })).toBeInTheDocument();
    expect(screen.getByRole("group", { name: "Görünüm" })).toBeInTheDocument();
  });
});
