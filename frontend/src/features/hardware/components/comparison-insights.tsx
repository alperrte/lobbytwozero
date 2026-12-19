"use client";

import { useId } from "react";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { ApiHttpError } from "@/shared/lib/api/client";
import { useComparisonInsights } from "../hooks/use-comparison-insights";
import { buildInsightSummary, insightUnit, type InsightLine } from "../schemas/comparison-insights";
import { productName } from "../schemas/spec-profile";
import type { InsightValue, Product } from "../types/hardware";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";

/** Backend karşılaştırma hassasiyeti (RAM gerçek gecikmesi 0,001 ns); gösterim bunun altına yuvarlamaz. */
const BACKEND_DECIMALS = 3;

/**
 * Tablonun üstündeki ölçüt notları. Her satır tek bir kayıtlı ölçüte dayanır ve değerlerini gösterir; genel performans,
 * "en iyi ürün" veya genel kazanan iddiası yoktur. Veri eksik/çelişkili ölçütlerde kimse öne çıkarılmaz.
 * Anonim kullanıcı (401) için yalnız kısa bir giriş ipucu görünür; diğer hatalarda sakin bir satır ve yeniden dene düğmesi.
 */
export function ComparisonInsights({ products }: { products: Product[] }) {
  const t = useTranslations("Hardware");
  const titleId = useId();
  const ids = products.map((product) => product.id);
  const result = useComparisonInsights(ids, products.length >= 2);
  const names = new Map(products.map((product) => [product.id, productName(product)]));

  if (result.loading && !result.data) {
    return <section aria-labelledby={titleId} aria-busy="true" className="rounded-2xl border border-border bg-surface p-4" data-testid="insights-loading">
      <h2 id={titleId} className="font-display text-sm font-semibold">{t("comparison.insights.title")}</h2>
      <span className="sr-only">{t("common.loading")}</span>
      <div aria-hidden="true" className="mt-3 space-y-2 motion-safe:animate-pulse">{[1, 2, 3].map((key) => <div key={key} className="h-4 rounded-control bg-surface-elevated" style={{ width: `${95 - key * 15}%` }} />)}</div>
    </section>;
  }
  if (result.error) {
    if (result.error instanceof ApiHttpError && result.error.status === 401) {
      return <p className="text-sm text-text-secondary" data-testid="insights-signin">{t("comparison.insights.signInHint")} <Link href="/login" className="font-semibold text-brand-text underline underline-offset-4">{t("common.signIn")}</Link></p>;
    }
    return <p className="flex flex-wrap items-center gap-2 text-sm text-text-secondary" data-testid="insights-error">
      {t("comparison.insights.error")}
      <button type="button" className={ovalButtonClass({ variant: "ghost", size: "compact" })} onClick={result.reload}>{t("common.reload")}</button>
    </p>;
  }
  if (!result.data) return null;
  const summary = buildInsightSummary(result.data);

  return <section aria-labelledby={titleId} className="rounded-2xl border border-border bg-surface p-4" data-testid="comparison-insights">
    <h2 id={titleId} className="font-display text-sm font-semibold">{t("comparison.insights.title")}</h2>
    {summary.insufficient ? <p className="mt-2 text-sm text-text-secondary">{t("comparison.insights.insufficient")}</p> : <ul className="mt-2 space-y-3 text-sm">
      {summary.lines.map((line) => <InsightItem key={`${line.kind}:${line.criterion}`} line={line} names={names} />)}
      {summary.withheld.length ? <li className="text-text-secondary" data-kind="withheld">
        <CriteriaList criteria={summary.withheld} />
      </li> : null}
    </ul>}
    <p className="mt-3 text-xs leading-5 text-text-secondary">{t("comparison.facts")}</p>
  </section>;
}

function useCriterionLabel() {
  const t = useTranslations("Hardware.comparison.insights");
  const locale = useLocale();
  const label = (criterion: string) => t.has(`criteria.${criterion}`) ? t(`criteria.${criterion}`) : criterion;
  /** Cümle başında ilk harf büyütülür (kısaltmalar zaten büyüktür). */
  const capital = (criterion: string) => { const text = label(criterion); return text.charAt(0).toLocaleUpperCase(locale) + text.slice(1); };
  return { label, capital };
}

function CriteriaList({ criteria }: { criteria: string[] }) {
  const t = useTranslations("Hardware.comparison.insights");
  const format = useFormatter();
  const { label, capital } = useCriterionLabel();
  const joined = format.list(criteria.map((criterion, index) => index === 0 ? capital(criterion) : label(criterion)), { type: "conjunction" });
  return <>{t("withheld", { criteria: joined })}</>;
}

function InsightItem({ line, names }: { line: InsightLine; names: Map<string, string> }) {
  const t = useTranslations("Hardware.comparison.insights");
  const tc = useTranslations("Hardware.comparison");
  const format = useFormatter();
  const { label, capital } = useCriterionLabel();
  /** Backend gerçek gecikmeyi 3 ondalıkla kıyaslar (ns); gösterim aynı hassasiyette kalır ki lider ile diğer ürün aynı metinde görünmesin. */
  const amount = (value: number, unit: string | null) => { const text = format.number(value, { maximumFractionDigits: BACKEND_DECIMALS }); return unit ? `${text} ${unit}` : text; };
  const unit = "unit" in line ? insightUnit(line.criterion, line.unit) : null;
  const valueText = (value: InsightValue) => value.number !== null ? amount(value.number, unit) : value.text ?? tc("missing");
  const basis = (values: InsightValue[]) => values.map((value) => `${names.get(value.productId) ?? ""}: ${valueText(value)}`).join(" · ");

  if (line.kind === "leader") {
    const product = format.list(line.leaderIds.map((id) => names.get(id) ?? ""), { type: "conjunction" });
    return <li data-kind="leader">
      <p className="font-medium">{t(line.direction === "higher" ? "leaderHigher" : "leaderLower", { criterion: label(line.criterion), product, value: amount(line.value, unit) })}</p>
      <p className="text-text-secondary">{t("leaderPriority", { criterion: label(line.criterion), product })}</p>
      <p className="text-xs text-text-secondary">{t("basis", { values: basis(line.values) })}</p>
    </li>;
  }
  if (line.kind === "tie") return <li data-kind="tie"><p>{t("tie", { criterion: capital(line.criterion), value: amount(line.value, unit) })}</p><p className="text-xs text-text-secondary">{t("basis", { values: basis(line.values) })}</p></li>;
  if (line.kind === "mismatch") return <li data-kind="mismatch"><p>{t("mismatch", { criterion: capital(line.criterion), values: basis(line.values) })}</p></li>;
  return <li data-kind="match"><p>{t("match", { criterion: capital(line.criterion), value: line.value })}</p></li>;
}
