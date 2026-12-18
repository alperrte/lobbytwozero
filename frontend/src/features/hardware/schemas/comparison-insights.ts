import type { ComparisonInsights, CriterionInsight, InsightValue } from "../types/hardware";

/** Sayısal ölçütte kayıtlı değere göre öne çıkan ürün(ler); genel performans iddiası değildir. */
export type InsightLine =
  | { kind: "leader"; criterion: string; direction: "higher" | "lower"; leaderIds: string[]; value: number; unit: string | null; values: InsightValue[] }
  | { kind: "tie"; criterion: string; value: number; unit: string | null; values: InsightValue[] }
  | { kind: "mismatch"; criterion: string; unit: string | null; values: InsightValue[] }
  | { kind: "match"; criterion: string; value: string };

export type InsightSummary = {
  /** Hiçbir ölçüt için güvenilir öneri üretilemediyse true; yalnız tek nötr cümle gösterilir. */
  insufficient: boolean;
  lines: InsightLine[];
  /** Bazı ürünlerde güvenilir veri olmayan (INCOMPLETE/CONFLICT) ölçütler; bunlar için lider adı verilmez. */
  withheld: string[];
};

/** Birim bazı ölçütlerde sabittir: veri hızı MT/s'dir (MHz değil), gerçek gecikme ns'dir. */
const fixedUnits: Record<string, string> = { dataRateMts: "MT/s", trueLatencyNs: "ns" };
export const insightUnit = (criterion: string, unit: string | null): string | null => fixedUnits[criterion] ?? (unit ? unit : null);

const valueOf = (insight: CriterionInsight, productId: string) => insight.values.find((value) => value.productId === productId);

function lineFor(insight: CriterionInsight): InsightLine | undefined {
  const unit = insightUnit(insight.criterion, insight.unit);
  switch (insight.status) {
    case "LEADER": {
      if (insight.preference === "MATCH" || insight.leaderProductIds.length === 0) return undefined;
      const value = valueOf(insight, insight.leaderProductIds[0])?.number;
      if (value === null || value === undefined) return undefined;
      return { kind: "leader", criterion: insight.criterion, direction: insight.preference === "LOWER" ? "lower" : "higher", leaderIds: insight.leaderProductIds, value, unit, values: insight.values };
    }
    case "TIE": {
      const value = insight.values.find((item) => item.number !== null)?.number;
      return value === null || value === undefined ? undefined : { kind: "tie", criterion: insight.criterion, value, unit, values: insight.values };
    }
    case "MISMATCH": return { kind: "mismatch", criterion: insight.criterion, unit, values: insight.values };
    case "MATCH": {
      const first = insight.values.find((item) => item.text !== null || item.number !== null);
      const text = first?.text ?? (first?.number !== null && first?.number !== undefined ? String(first.number) : undefined);
      return text === undefined ? undefined : { kind: "match", criterion: insight.criterion, value: text };
    }
    default: return undefined;
  }
}

/**
 * Sunucu yanıtını gösterim satırlarına çevirir. INCOMPLETE ve CONFLICT ölçütlerinden hiçbir zaman lider satırı üretilmez;
 * bunlar yalnız `withheld` listesine girer. Genel kazanan/performans satırı üretilmez.
 */
export function buildInsightSummary(insights: ComparisonInsights): InsightSummary {
  if (insights.overall === "INSUFFICIENT_DATA") return { insufficient: true, lines: [], withheld: [] };
  const lines: InsightLine[] = [];
  const withheld: string[] = [];
  for (const insight of insights.criteria) {
    if (insight.status === "INCOMPLETE" || insight.status === "CONFLICT") { withheld.push(insight.criterion); continue; }
    const line = lineFor(insight);
    if (line) lines.push(line);
  }
  return { insufficient: lines.length === 0 && withheld.length === 0, lines, withheld };
}
