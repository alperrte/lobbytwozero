"use client";

import { useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { HardwareError, HardwarePagination } from "@/features/hardware/components/hardware-ui";
import { safeExternalUrl } from "@/features/hardware/schemas/hardware";
import {
  categories, dealReportReasons, reportReasons,
  type DealModerationDetail, type ModerationReport, type ReviewModerationDetail
} from "@/features/hardware/types/hardware";
import { Link } from "@/shared/lib/i18n/navigation";
import { useHardwareCaseDetail } from "../hooks/use-hardware-case-detail";
import type { HardwareCase } from "../types/moderation.types";

const includes = <T extends string>(values: readonly T[], value: string): value is T => (values as readonly string[]).includes(value);

function ReviewContent({ detail }: { detail: ReviewModerationDetail }) {
  const t = useTranslations("AdminModeration.hardware");
  const hardware = useTranslations("Hardware");
  const { review } = detail;
  const product = review.product;
  return <div className="max-w-prose space-y-2">
    {product && <p className="break-words font-semibold">
      <Link className="text-brand-text underline" href={{ pathname: "/hardware/[productId]", params: { productId: review.productId } }}>
        {product.brandName ? `${product.brandName} · ${product.productName}` : product.productName}
      </Link>
    </p>}
    {product && includes(categories, product.category) && <p className="text-sm text-text-secondary">{hardware(`categories.${product.category}`)}</p>}
    <p className="text-sm">{review.rating === null ? t("unrated") : t("rating", { rating: review.rating })}</p>
    <p className="text-sm">{t("contentStatus", { status: t(`content.${review.status}`) })}</p>
    <p className="whitespace-pre-wrap break-words">{review.body}</p>
  </div>;
}

function DealContent({ detail }: { detail: DealModerationDetail }) {
  const t = useTranslations("AdminModeration.hardware");
  const hardware = useTranslations("Hardware");
  const format = useFormatter();
  const url = detail.sourceUrl ? safeExternalUrl(detail.sourceUrl) : undefined;
  const price = (value: number) => detail.currency
    ? format.number(value, { style: "currency", currency: detail.currency })
    : format.number(value);
  return <div className="max-w-prose space-y-2">
    {detail.title && <p className="break-words font-semibold">{detail.title}</p>}
    <p className="text-sm text-text-secondary">{hardware(`deals.categories.${detail.category}`)}</p>
    <p className="text-sm">{t("contentStatus", { status: t(`content.${detail.status}`) })}</p>
    {detail.body && <p className="whitespace-pre-wrap break-words">{detail.body}</p>}
    {detail.sourceName && <p className="break-words text-sm">{t("source", { name: detail.sourceName })}</p>}
    {detail.sourceUrl && <p className="break-all text-sm">{url
      ? <a className="text-brand-text underline" href={url} target="_blank" rel="noopener noreferrer nofollow">{detail.sourceUrl}</a>
      : detail.sourceUrl}</p>}
    {detail.oldPrice !== null && <p className="text-sm">{t("oldPrice", { price: price(detail.oldPrice) })}</p>}
    {detail.newPrice !== null && <p className="text-sm">{t("newPrice", { price: price(detail.newPrice) })}</p>}
    <p className="text-sm text-text-secondary">{t(detail.image ? "hasImage" : "noImage")}</p>
  </div>;
}

function ReportItem({ report, deal }: { report: ModerationReport; deal: boolean }) {
  const t = useTranslations("AdminModeration.hardware");
  const hardware = useTranslations("Hardware");
  const format = useFormatter();
  const reason = deal
    ? includes(dealReportReasons, report.reason) ? hardware(`deals.report.reasons.${report.reason}`) : report.reason
    : includes(reportReasons, report.reason) ? hardware(`reportReasons.${report.reason}`) : report.reason;
  return <li className="space-y-1 border-s-2 border-border ps-3 text-sm">
    <p className="font-semibold">{reason} · {t(`reportStatus.${report.status}`)}</p>
    {report.details && <p className="whitespace-pre-wrap break-words">{report.details}</p>}
    <p className="break-all text-text-secondary">{t("reporter", { id: report.reporterId })}</p>
    <p className="text-text-secondary">{format.dateTime(new Date(report.createdAt), { dateStyle: "medium", timeStyle: "short" })}</p>
  </li>;
}

/** Donanım incelemesi ya da kampanya vakasının içeriği ve raporları. Raporlayan kimliği yalnız moderatöre gösterilir. */
export function HardwareCaseDetail({ item }: { item: HardwareCase }) {
  const t = useTranslations("AdminModeration.hardware");
  const [page, setPage] = useState(0);
  const query = useHardwareCaseDetail(item, page);
  const content = query.data;
  return <div className="space-y-3">
    <p className="break-all text-sm text-text-secondary">{t("target", { id: item.targetId })}</p>
    {query.loading && !content && <p role="status">{t("detailLoading")}</p>}
    <HardwareError error={query.error} retry={query.reload} />
    {content && <>
      {content.kind === "review" ? <ReviewContent detail={content.detail} /> : <DealContent detail={content.detail} />}
      <h3 className="text-sm font-semibold">{t("reportList", { count: content.detail.totalReports })}</h3>
      <ul className="space-y-2">
        {content.detail.reports.map(report => <ReportItem key={report.id} report={report} deal={content.kind === "deal"} />)}
      </ul>
      <HardwarePagination page={page} totalPages={content.detail.totalPages} onPage={setPage} />
    </>}
  </div>;
}
