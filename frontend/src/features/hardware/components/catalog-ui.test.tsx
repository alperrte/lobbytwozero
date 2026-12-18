import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import en from "@/shared/lib/i18n/messages/en.json";
import type { Category, Product } from "../types/hardware";
import { ComparisonView } from "./comparison-view";
import { ProductSpecificationTable } from "./specification-table";

vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ children }: { children: React.ReactNode; href: unknown }) => <a href="#">{children}</a>,
  usePathname: () => "/hardware"
}));

const empty = { capacityGb: null, clockMhz: null, coreCount: null, powerWatts: null, memoryType: null, socket: null, interfaceType: null, formFactor: null };
const typed = (map: Record<string, { number?: number | null; text?: string | null; unit?: string | null }>) =>
  ({ provider: "PC_PART_DATASET", typedSpecifications: Object.fromEntries(Object.entries(map).map(([key, value]) => [key, { number: null, text: null, unit: null, ...value }])) });
const make = (id: string, category: Category, model: string, map: Parameters<typeof typed>[0]): Product =>
  ({ id, category, model, brands: [{ id: "b", name: "Marka", status: "ACTIVE", version: 1 }], specifications: empty, status: "ACTIVE", version: 1, source: typed(map) });
const wrap = (node: React.ReactNode, locale: "tr" | "en" = "tr") => render(<NextIntlClientProvider locale={locale} messages={locale === "tr" ? tr : en}>{node}</NextIntlClientProvider>);

describe("ComparisonView", () => {
  const left = make("a", "STORAGE", "Alfa", { storageType: { text: "SSD" }, capacityGb: { number: 1000, unit: "GB" }, interfaceType: { text: "M.2 PCIe 4.0 X4" }, cacheMb: { number: 1024, unit: "MB" } });
  const right = make("b", "STORAGE", "Beta", { storageType: { text: "SSD" }, capacityGb: { number: 2000, unit: "GB" }, interfaceType: { text: "M.2 PCIe 4.0 X4" } });

  it("aynı, farklı ve kayıtsız alanları işaretler; eksik değer tire olur, kazanan ilan edilmez", () => {
    wrap(<ComparisonView products={[left, right]} />);
    const rows = screen.getAllByRole("row");
    const byState = (state: string) => rows.filter((row) => row.getAttribute("data-state") === state);
    expect(byState("similar")).toHaveLength(2);
    expect(byState("different")).toHaveLength(1);
    expect(byState("missing")).toHaveLength(1);
    expect(within(byState("different")[0]).getByText("1 TB")).toBeInTheDocument();
    expect(within(byState("different")[0]).getByText("2 TB")).toBeInTheDocument();
    expect(within(byState("missing")[0]).getByText("—")).toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent("1 farklı, 2 aynı, 1 kayıtsız alan");
    expect(screen.queryByText(/kazanan|daha iyi|winner|better/i, { selector: "td, th:not([scope=col])" })).not.toBeInTheDocument();
  });
  it("yalnız farklıları göster düğmesi benzer ve kayıtsız satırları gizler", () => {
    wrap(<ComparisonView products={[left, right]} />);
    fireEvent.click(screen.getByRole("button", { name: "Yalnız farklıları göster" }));
    const rows = screen.getAllByRole("row").filter((row) => row.hasAttribute("data-state"));
    expect(rows).toHaveLength(1);
    expect(rows[0]).toHaveAttribute("data-state", "different");
  });
  it("dört ürünü yan yana gösterir; bir ürün eksikse satır kayıtsız sayılır, hepsi aynıysa benzer olur", () => {
    const third = make("c", "STORAGE", "Gama", { storageType: { text: "SSD" }, capacityGb: { number: 1000, unit: "GB" }, interfaceType: { text: "M.2 PCIe 4.0 X4" } });
    const fourth = make("d", "STORAGE", "Delta", { storageType: { text: "SSD" }, capacityGb: { number: 500, unit: "GB" }, interfaceType: { text: "M.2 PCIe 4.0 X4" } });
    wrap(<ComparisonView products={[left, right, third, fourth]} />);
    expect(screen.getAllByRole("columnheader")).toHaveLength(5);
    const rows = screen.getAllByRole("row").filter((row) => row.hasAttribute("data-state"));
    const state = (name: string) => rows.filter((row) => row.getAttribute("data-state") === name);
    expect(state("different")).toHaveLength(1);
    expect(state("similar")).toHaveLength(2);
    expect(state("missing")).toHaveLength(1);
    expect(within(state("different")[0]).getAllByRole("cell")).toHaveLength(4);
    expect(screen.getByRole("status")).toHaveTextContent("1 farklı, 2 aynı, 1 kayıtsız alan");
  });
  it("onRemove verilirse her ürün için çıkar düğmesi çıkar ve ilgili ürünü bildirir", () => {
    const onRemove = vi.fn();
    wrap(<ComparisonView products={[left, right]} onRemove={onRemove} />);
    fireEvent.click(screen.getByRole("button", { name: /Beta .*karşılaştırmadan çıkar/ }));
    expect(onRemove).toHaveBeenCalledWith(right);
  });
  it("İngilizce arayüzde etiketler ve sayı biçimi yerelleşir", () => {
    wrap(<ComparisonView products={[left, right]} />, "en");
    expect(screen.getByRole("button", { name: "Show differences only" })).toBeInTheDocument();
    expect(screen.getByText("Capacity")).toBeInTheDocument();
  });
});

describe("ProductSpecificationTable", () => {
  it("kategoriye özel satırları gösterir, kayıtsız alanda tire ve erişilebilir metin verir", () => {
    wrap(<ProductSpecificationTable product={make("g", "GPU", "PULSE", { chipset: { text: "Radeon RX 7900 XTX" }, capacityGb: { number: 24, unit: "GB" }, boostClockMhz: { number: 2500, unit: "MHz" } })} />);
    expect(screen.getByText("Grafik işlemci")).toBeInTheDocument();
    expect(screen.getByText("Radeon RX 7900 XTX")).toBeInTheDocument();
    expect(screen.getByText("24 GB")).toBeInTheDocument();
    expect(screen.getByText("Kart uzunluğu")).toBeInTheDocument();
    expect(screen.getAllByText("Kayıtlı değil").length).toBeGreaterThan(0);
    expect(screen.queryByText(/fiyat|stok|sepet/i)).not.toBeInTheDocument();
  });
});

describe("ComparisonView satır durumu görselleri", () => {
  const left = make("a", "STORAGE", "Alfa", { storageType: { text: "SSD" }, capacityGb: { number: 1000, unit: "GB" }, cacheMb: { number: 1024, unit: "MB" } });
  const right = make("b", "STORAGE", "Beta", { storageType: { text: "SSD" }, capacityGb: { number: 2000, unit: "GB" } });
  const row = (state: string) => screen.getAllByRole("row").find((item) => item.getAttribute("data-state") === state)!;

  it("her satır ikon + metin etiketi taşır (Farklı / Aynı / Kayıt yok); durum yalnız renge bağlı değildir", () => {
    wrap(<ComparisonView products={[left, right]} />);
    for (const [state, label] of [["different", "Farklı"], ["similar", "Aynı"], ["missing", "Kayıt yok"]] as const) {
      const marker = within(row(state)).getByTestId("row-state");
      expect(marker).toHaveTextContent(label);
      expect(marker.querySelector("svg")).not.toBeNull();
    }
  });
  it("satır durumları nötr, token tabanlı farklı yüzey sınıflarıyla ayrılır", () => {
    wrap(<ComparisonView products={[left, right]} />);
    const cell = (state: string) => within(row(state)).getAllByRole("cell")[0].className;
    expect(new Set([cell("different"), cell("similar"), cell("missing")]).size).toBe(3);
    for (const state of ["different", "similar", "missing"]) expect(row(state).className + cell(state)).not.toMatch(/#[0-9a-f]{3,8}|rgb\(|(red|green|amber|emerald|yellow)-\d/);
  });
  it("satır başlığı ilk sütunda yapışkandır ve tablo kendi kabında yatay kayar", () => {
    wrap(<ComparisonView products={[left, right]} />);
    const header = within(row("different")).getByRole("rowheader");
    expect(header.className).toMatch(/\bsticky\b/);
    expect(header.className).toMatch(/\bstart-0\b/);
    expect(screen.getByRole("table").parentElement?.className).toMatch(/overflow-x-auto/);
  });
  it("İngilizce etiketler yerelleşir", () => {
    wrap(<ComparisonView products={[left, right]} />, "en");
    expect(within(row("different")).getByTestId("row-state")).toHaveTextContent("Different");
  });
});
