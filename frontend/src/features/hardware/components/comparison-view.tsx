"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { ScrollRegion } from "@/shared/components/ui/scroll-region";
import { formatSpec, productName, productSubtitle, readSpec, specProfiles, specSignature } from "../schemas/spec-profile";
import type { Product } from "../types/hardware";
import { HardwareProductVisual } from "./hardware-product-visual";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";

type RowState = "similar" | "different" | "missing";
/**
 * Satır durumu yalnız renkle anlatılmaz: her satırda ikon + yazı etiketi vardır. Zemin tonları nötr, opak tokenlardır
 * (yapışkan ilk sütun kaydırılan hücreleri örtebilsin diye saydam değildir).
 */
const stateStyle: Record<RowState, { row: string; cell: string }> = {
  similar: { row: "border-s-2 border-s-transparent", cell: "bg-surface" },
  different: { row: "border-s-2 border-s-primary", cell: "bg-surface-elevated" },
  missing: { row: "border-s-2 border-s-transparent text-text-secondary", cell: "bg-background" }
};
const statePaths: Record<RowState, string> = {
  different: "M5 8h14M5 16h14M16 4 8 20",
  similar: "M5 9h14M5 15h14",
  missing: "M7 12h10"
};
function StateIcon({ state }: { state: RowState }) {
  return <svg viewBox="0 0 24 24" className="size-3.5 shrink-0" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeDasharray={state === "missing" ? "2 3" : undefined} aria-hidden="true" focusable="false"><path d={statePaths[state]} /></svg>;
}

/**
 * Yan yana teknik karşılaştırma (iki ile dört ürün). Yalnız kayıtlı değerler gösterilir; eksik değer "—" olur,
 * "kazanan" ilan edilmez ve eksik alan "aynı" sayılmaz. Tüm ürünler aynı kategoriden olmalıdır.
 */
export function ComparisonView({ products, onRemove }: { products: Product[]; onRemove?: (product: Product) => void }) {
  const t = useTranslations("Hardware");
  const locale = useLocale();
  const [onlyDifferences, setOnlyDifferences] = useState(false);
  const labels = { yes: t("visual.yes"), no: t("visual.no") };
  const category = products[0]?.category;
  const keys = (category ? specProfiles[category]?.detail : undefined) ?? [];
  const rows = keys.map((key) => {
    const values = products.map((product) => readSpec(product, key));
    const recorded = values.filter((value) => value !== undefined);
    const state: RowState = recorded.length < values.length ? "missing"
      : new Set(recorded.map((value) => specSignature(value))).size === 1 ? "similar" : "different";
    return { key, state, cells: values.map((value) => formatSpec(value, locale, labels)) };
  }).filter((row) => row.cells.some((cell) => cell !== undefined));
  const count = (state: RowState) => rows.filter((row) => row.state === state).length;
  const visible = onlyDifferences ? rows.filter((row) => row.state === "different") : rows;
  const states: RowState[] = ["different", "similar", "missing"];

  return <div className="space-y-4" data-testid="comparison-view">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <p role="status" className="text-sm text-text-secondary">{t("comparison.summary", { different: count("different"), same: count("similar"), missing: count("missing") })}</p>
      <button type="button" className={ovalButtonClass({ size: "compact" })} aria-pressed={onlyDifferences} onClick={() => setOnlyDifferences(!onlyDifferences)}>
        {t(onlyDifferences ? "comparison.showAll" : "comparison.onlyDifferences")}
      </button>
    </div>
    <ul className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-text-secondary" aria-label={t("comparison.legend")}>
      {states.map((state) => <li key={state} className="flex items-center gap-2">
        <StateIcon state={state} />
        {t(`comparison.${state}`)}
      </li>)}
    </ul>
    <ScrollRegion label={t("comparison.title")} className="rounded-panel border border-border">
      <table className="w-full table-fixed border-collapse text-start text-sm" style={{ minWidth: `${9 + products.length * 13}rem` }}>
        <caption className="sr-only">{t("comparison.title")}</caption>
        <thead>
          <tr className="align-bottom">
            <th scope="col" className="sticky start-0 z-10 w-36 bg-surface p-3 text-start text-xs font-medium text-text-secondary sm:w-44">{t("comparison.property")}</th>
            {products.map((item) => <th scope="col" key={item.id} className="p-3 text-start align-top">
              <div className="flex flex-col gap-3">
                <HardwareProductVisual product={item} variant="compact" className="h-12 w-20 rounded-control bg-background" />
                <div className="min-w-0">
                  <Link href={{ pathname: "/hardware/[productId]", params: { productId: item.id } }} className="block break-words font-display text-sm font-semibold leading-5 hover:text-brand-text">{productName(item)}</Link>
                  <p className="mt-0.5 break-words text-xs font-normal text-text-secondary">{productSubtitle(item) ?? t(`categories.${item.category}`)}</p>
                </div>
                {onRemove ? <button type="button" className={ovalButtonClass({ size: "compact", className: "w-fit" })} onClick={() => onRemove(item)} aria-label={t("visual.removeProduct", { model: productName(item) })}>{t("visual.removeShort")}</button> : null}
              </div>
            </th>)}
          </tr>
        </thead>
        <tbody>
          {visible.map((row) => <tr key={row.key} data-state={row.state} className={`border-t border-border ${stateStyle[row.state].row}`}>
            <th scope="row" className={`sticky start-0 z-10 p-3 text-start text-sm font-normal text-text-secondary ${stateStyle[row.state].cell}`}>
              <span className="block break-words">{t(`fields.${category}.${row.key}`)}</span>
              <span className="mt-1 flex items-center gap-1 text-xs font-medium text-text-secondary" data-testid="row-state"><StateIcon state={row.state} />{t(`comparison.${row.state}`)}</span>
            </th>
            {row.cells.map((cell, index) => <td key={products[index].id} className={`break-words p-3 font-medium ${stateStyle[row.state].cell}`}>{cell ?? <span className="text-text-secondary">—</span>}</td>)}
          </tr>)}
          {visible.length === 0 ? <tr className="border-t border-border"><td colSpan={products.length + 1} className="p-4 text-sm text-text-secondary">{t(rows.length ? "comparison.noDifferences" : "visual.noSpecs")}</td></tr> : null}
        </tbody>
      </table>
    </ScrollRegion>
    <p className="text-xs text-text-secondary">{t("productVisual.representative")}</p>
  </div>;
}
