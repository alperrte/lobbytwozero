import { render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import en from "@/shared/lib/i18n/messages/en.json";
import { buildInsightSummary } from "../schemas/comparison-insights";
import type { ComparisonInsights, CriterionInsight, Product } from "../types/hardware";
import { ComparisonInsights as InsightsBlock } from "./comparison-insights";

vi.mock("@/shared/lib/i18n/navigation", () => ({ Link: ({ children }: { children: React.ReactNode }) => <a href="#">{children}</a> }));
const insightsCall = vi.fn();
vi.mock("../services/hardware-api", () => ({ hardwareApi: { comparisonInsights: (ids: string[]) => insightsCall(ids) } }));

const A = "a0000000-0000-4000-8000-000000000001";
const B = "b0000000-0000-4000-8000-000000000002";
const product = (id: string, model: string): Product => ({ id, category: "RAM", model, brands: [], specifications: {}, status: "ACTIVE", version: 1 }) as unknown as Product;
const products = [product(A, "Alfa"), product(B, "Beta")];
const criterion = (over: Partial<CriterionInsight> & Pick<CriterionInsight, "criterion" | "status">): CriterionInsight => ({
  unit: null, preference: "HIGHER", leaderProductIds: [], missingProductIds: [], values: [{ productId: A, number: 1, text: null }, { productId: B, number: 2, text: null }], ...over
});
const response = (criteria: CriterionInsight[], overall: ComparisonInsights["overall"] = "NO_SINGLE_WINNER"): ComparisonInsights => ({ category: "RAM", productIds: [A, B], overall, criteria });
const show = (locale: "tr" | "en" = "tr") => render(<NextIntlClientProvider locale={locale} messages={locale === "tr" ? tr : en}><InsightsBlock products={products} /></NextIntlClientProvider>);

describe("buildInsightSummary", () => {
  it("LEADER yüksek/düşük tercihini yönle eşler", () => {
    const summary = buildInsightSummary(response([
      criterion({ criterion: "capacityGb", unit: "GB", status: "LEADER", leaderProductIds: [B], values: [{ productId: A, number: 8, text: null }, { productId: B, number: 16, text: null }] }),
      criterion({ criterion: "trueLatencyNs", unit: "ns", preference: "LOWER", status: "LEADER", leaderProductIds: [A], values: [{ productId: A, number: 10, text: null }, { productId: B, number: 12, text: null }] })
    ]));
    expect(summary.lines).toMatchObject([{ kind: "leader", direction: "higher", leaderIds: [B], value: 16 }, { kind: "leader", direction: "lower", leaderIds: [A], value: 10 }]);
  });
  it("TIE, MATCH ve MISMATCH lider üretmez", () => {
    const summary = buildInsightSummary(response([
      criterion({ criterion: "capacityGb", status: "TIE", values: [{ productId: A, number: 8, text: null }, { productId: B, number: 8, text: null }] }),
      criterion({ criterion: "memoryType", preference: "MATCH", status: "MATCH", values: [{ productId: A, number: null, text: "DDR5" }, { productId: B, number: null, text: "DDR5" }] }),
      criterion({ criterion: "dataRateMts", status: "MISMATCH", missingProductIds: [] })
    ]));
    expect(summary.lines.map((line) => line.kind)).toEqual(["tie", "match", "mismatch"]);
    expect(summary.lines.some((line) => "leaderIds" in line)).toBe(false);
  });
  it("INCOMPLETE ve CONFLICT ölçütleri lider satırı üretmez, yalnız geri tutulan listeye girer", () => {
    const summary = buildInsightSummary(response([
      criterion({ criterion: "capacityGb", status: "INCOMPLETE", leaderProductIds: [B], missingProductIds: [A] }),
      criterion({ criterion: "dataRateMts", status: "CONFLICT", leaderProductIds: [A] })
    ]));
    expect(summary.lines).toEqual([]);
    expect(summary.withheld).toEqual(["capacityGb", "dataRateMts"]);
  });
  it("INSUFFICIENT_DATA tek nötr duruma iner", () => {
    expect(buildInsightSummary(response([criterion({ criterion: "capacityGb", status: "LEADER", leaderProductIds: [B] })], "INSUFFICIENT_DATA"))).toEqual({ insufficient: true, lines: [], withheld: [] });
  });
  it("RAM veri hızı MT/s, gerçek gecikme ns birimiyle gelir (MHz değil)", () => {
    const summary = buildInsightSummary(response([criterion({ criterion: "dataRateMts", unit: "MHz", status: "LEADER", leaderProductIds: [B] })]));
    expect(summary.lines[0]).toMatchObject({ unit: "MT/s" });
  });
});

describe("ComparisonInsights", () => {
  beforeEach(() => { insightsCall.mockReset(); });

  it("TR: üstün değer cümlesi, öncelik cümlesi ve dayanak değerleri; genel kazanan yok", async () => {
    insightsCall.mockResolvedValue(response([
      criterion({ criterion: "capacityGb", unit: "GB", status: "LEADER", leaderProductIds: [B], values: [{ productId: A, number: 8, text: null }, { productId: B, number: 16, text: null }] }),
      criterion({ criterion: "trueLatencyNs", unit: "ns", preference: "LOWER", status: "LEADER", leaderProductIds: [A], values: [{ productId: A, number: 10, text: null }, { productId: B, number: 12.5, text: null }] }),
      criterion({ criterion: "dataRateMts", unit: "MT/s", status: "TIE", values: [{ productId: A, number: 6000, text: null }, { productId: B, number: 6000, text: null }] }),
      criterion({ criterion: "memoryType", preference: "MATCH", status: "MISMATCH", values: [{ productId: A, number: null, text: "DDR4" }, { productId: B, number: null, text: "DDR5" }] })
    ]));
    show();
    const block = await screen.findByTestId("comparison-insights");
    expect(within(block).getByText("Kayıtlı kapasite değeri daha yüksek: Beta (16 GB)")).toBeInTheDocument();
    expect(within(block).getByText("Öncelik kapasite ise Beta öne çıkıyor.")).toBeInTheDocument();
    expect(within(block).getByText("Kayıtlı değerler: Alfa: 8 GB · Beta: 16 GB")).toBeInTheDocument();
    expect(within(block).getByText("Kayıtlı gerçek gecikme (CL × 2000 / MT/s) değeri daha düşük: Alfa (10 ns)")).toBeInTheDocument();
    expect(within(block).getByText("Veri hızı: kayıtlı değerler eşit (6.000 MT/s)")).toBeInTheDocument();
    expect(within(block).getByText("Bellek türü: ürünler farklı (Alfa: DDR4 · Beta: DDR5); sayısal karşılaştırma yapılmadı")).toBeInTheDocument();
    expect(block.querySelector("ul")?.textContent).not.toMatch(/en iyi|kazanan|genel performans|best|winner|overall/i);
    expect(insightsCall).toHaveBeenCalledWith([A, B]);
  });
  it("eksik/çelişkili ölçütte kimse öne çıkarılmaz; nötr tek satır gösterilir", async () => {
    insightsCall.mockResolvedValue(response([
      criterion({ criterion: "capacityGb", status: "INCOMPLETE", leaderProductIds: [B], missingProductIds: [A] }),
      criterion({ criterion: "dataRateMts", status: "CONFLICT" })
    ]));
    show();
    const block = await screen.findByTestId("comparison-insights");
    expect(block.textContent).toContain("Kapasite ve veri hızı: bazı ürünlerde güvenilir veri yok, öneri üretilmedi");
    expect(block.textContent).not.toMatch(/öne çıkıyor|daha yüksek|daha düşük/);
  });
  it("yetersiz veride tek nötr cümle gösterir", async () => {
    insightsCall.mockResolvedValue(response([], "INSUFFICIENT_DATA"));
    show();
    expect(await screen.findByText("Bu ürünler için güvenilir öneri üretecek kadar veri yok.")).toBeInTheDocument();
  });
  it("İngilizce metinler ve sayı biçimi yerelleşir", async () => {
    insightsCall.mockResolvedValue(response([criterion({ criterion: "capacityGb", unit: "GB", status: "LEADER", leaderProductIds: [B], values: [{ productId: A, number: 1000, text: null }, { productId: B, number: 2000, text: null }] })]));
    show("en");
    expect(await screen.findByText("Recorded capacity is higher: Beta (2,000 GB)")).toBeInTheDocument();
    expect(screen.getByText("If capacity is your priority, Beta stands out.")).toBeInTheDocument();
  });
  it("gerçek gecikme farkı yalnız üçüncü ondalıkta olsa da iki değer ayrı gösterilir", async () => {
    insightsCall.mockResolvedValue(response([
      criterion({ criterion: "trueLatencyNs", unit: "ns", preference: "LOWER", status: "LEADER", leaderProductIds: [A], values: [{ productId: A, number: 10.001, text: null }, { productId: B, number: 10.004, text: null }] })
    ]));
    show();
    const block = await screen.findByTestId("comparison-insights");
    expect(within(block).getByText("Kayıtlı gerçek gecikme (CL × 2000 / MT/s) değeri daha düşük: Alfa (10,001 ns)")).toBeInTheDocument();
    expect(within(block).getByText("Kayıtlı değerler: Alfa: 10,001 ns · Beta: 10,004 ns")).toBeInTheDocument();
  });
  it("DDR4 ve DDR5 farklıyken MISMATCH satırı da MT/s ve ns birimini korur", async () => {
    insightsCall.mockResolvedValue(response([
      criterion({ criterion: "dataRateMts", unit: "MHz", preference: "HIGHER", status: "MISMATCH", values: [{ productId: A, number: 3200, text: null }, { productId: B, number: 6000, text: null }] }),
      criterion({ criterion: "trueLatencyNs", unit: "ns", preference: "LOWER", status: "MISMATCH", values: [{ productId: A, number: 10, text: null }, { productId: B, number: 10.001, text: null }] }),
      criterion({ criterion: "memoryType", preference: "MATCH", status: "MISMATCH", values: [{ productId: A, number: null, text: "DDR4" }, { productId: B, number: null, text: "DDR5" }] })
    ]));
    show();
    const block = await screen.findByTestId("comparison-insights");
    expect(within(block).getByText("Veri hızı: ürünler farklı (Alfa: 3.200 MT/s · Beta: 6.000 MT/s); sayısal karşılaştırma yapılmadı")).toBeInTheDocument();
    expect(block.textContent).toContain("Alfa: 10 ns · Beta: 10,001 ns");
    expect(within(block).getByText("Bellek türü: ürünler farklı (Alfa: DDR4 · Beta: DDR5); sayısal karşılaştırma yapılmadı")).toBeInTheDocument();
  });
  it("yüklenirken iskelet gösterir", () => {
    insightsCall.mockReturnValue(new Promise(() => undefined));
    show();
    expect(screen.getByTestId("insights-loading")).toHaveAttribute("aria-busy", "true");
  });
  it("hata durumunda başarı iddia etmez ve yeniden dene sunar", async () => {
    insightsCall.mockRejectedValueOnce(new Error("boom"));
    show();
    await waitFor(() => expect(screen.getByTestId("insights-error")).toBeInTheDocument());
    expect(screen.queryByTestId("comparison-insights")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Yeniden yükle" })).toBeInTheDocument();
  });
});
