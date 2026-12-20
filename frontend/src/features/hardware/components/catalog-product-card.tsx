"use client";

import { useLocale, useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { useComparison } from "./comparison-provider";
import { CatalogIcon } from "./catalog-icons";
import { HardwareProductVisual } from "./hardware-product-visual";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { cardSpecKeys, formatSpec, productName, productSubtitle, readSpec } from "../schemas/spec-profile";
import type { Product } from "../types/hardware";
import styles from "./catalog-styles";

export function CatalogProductCard({ product }: { product: Product }) {
  const t = useTranslations("Hardware");
  const locale = useLocale();
  const selection = useComparison();
  const selected = selection.products.some((item) => item.id === product.id);
  const labels = { yes: t("visual.yes"), no: t("visual.no") };
  const keys = cardSpecKeys(product, 4);
  const name = productName(product);
  const subtitle = productSubtitle(product);
  const review = product.reviewSummary;
  const href = { pathname: "/hardware/[productId]" as const, params: { productId: product.id } };

  return <article className={styles.card} data-selected={selected} data-testid="catalog-product">
    <div className={styles.media}>
      <label className={styles.cardCheck}>
        <input type="checkbox" aria-label={t("visual.selectProduct", { model: name })} checked={selected} onChange={() => selection.toggle(product)} />
      </label>
      <span className={styles.badge}>{t(`categories.${product.category}`)}</span>
      <HardwareProductVisual product={product} />
    </div>
    <div className={styles.cardBody}>
      <h2 className={styles.productName}><Link href={href} title={name}>{name}</Link></h2>
      <div className="min-w-0">
        {subtitle ? <p className={styles.productDescription} title={subtitle}>{subtitle}</p> : null}
        {review ? <p className="text-xs text-text-secondary">
          {review.reviewCount === 0 ? t("visual.noReviews") : review.averageRating === null
            ? t("visual.reviewCount", { count: review.reviewCount })
            : t("visual.reviewSummary", { count: review.reviewCount, rating: review.averageRating })}
        </p> : null}
      </div>
      <dl className={styles.specList}>
        {keys.length ? keys.map((key) => <div className={styles.specRow} key={key}>
          <CatalogIcon name={product.category} />
          <dt>{t(`fields.${product.category}.${key}`)}</dt><dd>{formatSpec(readSpec(product, key), locale, labels)}</dd>
        </div>) : <div className={styles.noSpecs}><dt className="sr-only">{t("detail.specifications")}</dt><dd>{t("visual.noSpecs")}</dd></div>}
      </dl>
      <div className={styles.actions}>
        <Link href={href} className={ovalButtonClass({ variant: "primary", size: "compact", className: "min-w-0" })}><CatalogIcon name="detail" className="size-4 shrink-0" />{t("visual.details")}</Link>
        <button type="button" className={ovalButtonClass({ variant: "secondary", size: "compact", className: "min-w-0 aria-pressed:border-primary aria-pressed:text-brand-text" })} aria-pressed={selected} aria-label={t(selected ? "comparison.remove" : "comparison.add")} onClick={() => selection.toggle(product)}>
          <CatalogIcon name="compare" className="size-4 shrink-0" />{t(selected ? "visual.removeShort" : "visual.compareShort")}
        </button>
      </div>
    </div>
  </article>;
}
