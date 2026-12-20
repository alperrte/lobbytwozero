"use client";
import { useTranslations } from "next-intl";
import { productName } from "../schemas/spec-profile";
import type { Product } from "../types/hardware";
import { CatalogIcon } from "./catalog-icons";
import { HardwareProductVisual } from "./hardware-product-visual";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import styles from "./catalog-styles";

export function CatalogComparisonBar({ products, onRemove, onClear, onCompare, minimum, maximum, selectionError }: {
  products: Product[]; onRemove: (product: Product) => void; onClear: () => void; onCompare: () => void; minimum: number; maximum: number; selectionError: boolean;
}) {
  const t = useTranslations("Hardware");
  return <section aria-label={t("comparison.title")} className={styles.comparisonBar}>
    <div className={styles.comparisonIntro}><CatalogIcon name="compare" /><div><strong>{t("visual.comparisonList")}</strong><span>{t("comparison.selected", { count: products.length, max: maximum })}</span></div></div>
    <div className={styles.selectionItems}>{products.map((product) => <div className={styles.selectionItem} key={product.id}>
      <HardwareProductVisual product={product} variant="compact" className={styles.selectionArt} />
      <div><p title={productName(product)}>{productName(product)}</p><small>{t(`categories.${product.category}`)}</small></div>
      <button type="button" className={ovalButtonClass({ variant: "icon", size: "compact", className: "ms-auto shrink-0" })} aria-label={t("visual.removeProduct", { model: productName(product) })} onClick={() => onRemove(product)}><span aria-hidden="true">×</span></button>
    </div>)}</div>
    <div className={styles.selectionControls}>
      <button type="button" className={ovalButtonClass({ variant: "ghost", size: "compact" })} onClick={onClear}>{t("common.clear")}</button>
      <button type="button" className={ovalButtonClass({ variant: "primary", size: "compact", className: "max-[559px]:flex-1" })} disabled={products.length < minimum} onClick={onCompare}>{t("visual.openComparison")}<CatalogIcon name="arrow" /></button>
    </div>
    {selectionError ? <p role="status" className={styles.selectionError}>{t("comparison.limit", { max: maximum })}</p> : null}
  </section>;
}
