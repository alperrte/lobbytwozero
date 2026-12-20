"use client";
import { useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { StarRating } from "@/shared/components/ui/star-rating";
import { useAuthorProfiles } from "@/features/user/hooks/use-author-profiles";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import type { Review } from "../types/hardware";
import { AuthorByline } from "@/shared/components/ui/author-byline";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { ovalPanel, HardwareEmpty, HardwareError, HardwareLoading, HardwarePagination } from "./hardware-ui";
import { ReportReviewForm, ReviewForm } from "./review-form";

export function ProductReviews({ productId }: { productId: string }) {
  const authorText = useTranslations("Hardware.author");
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const [page, setPage] = useState(0);
  const [editor, setEditor] = useState<Review | "new">();
  const [deleting, setDeleting] = useState<Review>();
  const [reporting, setReporting] = useState<string>();
  const reviews = useHardwareQuery(`reviews:${productId}:${page}`, (signal) => hardwareApi.reviews(productId, page, signal));
  // Sunucu görüntüleyenin kendi değerlendirmesini listenin başına koyar; düzenleme düğmesi bunu kullanır.
  const ownReview = reviews.data?.items.find((review) => review.ownedByActor && review.status === "VISIBLE");
  const authors = useAuthorProfiles(reviews.data?.items.map((review) => review.authorId) ?? []);
  const average = reviews.data?.summary.averageRating ?? null;
  const mutation = useHardwareMutation(reviews.reload);
  const refresh = reviews.reload;
  function reviewCard(review: Review) {
    return <article key={review.id} className={`${ovalPanel} p-5`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 space-y-2">
          <AuthorByline unavailableLabel={authorText("unavailable")} profile={review.authorId ? authors.profiles.get(review.authorId.toLowerCase()) : undefined} resolved={authors.resolved} own={review.ownedByActor} />
          <div className="flex flex-wrap items-center gap-2 text-xs text-text-secondary">
            {review.ownedByActor ? <span className="rounded-full border border-primary/40 bg-primary/10 px-2 py-0.5 font-semibold text-brand-text">{t("reviews.yours")}</span> : null}
            <time dateTime={review.createdAt}>{format.dateTime(new Date(review.createdAt), { dateStyle: "medium" })}</time>
          </div>
        </div>
        <StarRating size="sm" value={review.rating} label={t("reviews.ratingLabel")} emptyText={t("reviews.noRating")} formatValue={(value) => t("reviews.ratingValue", { rating: value })} showText />
      </div>
      <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-7">{review.body}</p>
      <div className="mt-4 flex flex-wrap gap-2">{review.ownedByActor ? <>
        {review.status === "VISIBLE" ? <button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setEditor(review)}>{t("common.edit")}</button> : <span className="text-sm text-warning">{t("reviews.hidden")}</span>}
        <button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setDeleting(review)}>{t("common.delete")}</button>
      </> : <button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setReporting(review.id)}>{t("reviews.report")}</button>}</div>
    </article>;
  }
  return <section id="reviews" className="mt-8 space-y-5 border-t border-border pt-7">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 className="font-display text-2xl font-semibold">{t("reviews.title")}</h2>
        {reviews.data ? (average === null
          ? <p className="mt-1 text-sm text-text-secondary">{t("reviews.unrated")}</p>
          : <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1">
            <StarRating size="sm" value={average} label={t("reviews.ratingLabel")} emptyText={t("reviews.unrated")} formatValue={(value) => t("reviews.averageAria", { rating: format.number(value, { maximumFractionDigits: 1 }) })} />
            <span className="text-sm font-semibold">{t("reviews.ratingValue", { rating: Number(average.toFixed(1)) })}</span>
            <span className="text-sm text-text-secondary">{t("reviews.ratedBy", { count: reviews.data.summary.ratedReviews })}</span>
          </div>) : null}
      </div>
      {reviews.data ? <div className="flex flex-wrap gap-2">
        <button type="button" className={ovalButtonClass({ variant: "primary" })} onClick={() => setEditor(ownReview ?? "new")}>{t(ownReview ? "reviews.editMine" : "reviews.write")}</button>
      </div> : null}
    </div>
    {reviews.loading ? <HardwareLoading /> : null}
    <HardwareError error={reviews.error} retry={reviews.reload} />
    {reviews.data?.items.length === 0 ? <HardwareEmpty title={t("reviews.emptyTitle")} description={t("reviews.emptyDescription")} /> : null}
    <div className="space-y-4">{reviews.data?.items.map(reviewCard)}</div>
    {reviews.data ? <HardwarePagination page={page} totalPages={reviews.data.totalPages} onPage={setPage} /> : null}
    {editor ? <ReviewForm productId={productId} review={editor === "new" ? undefined : editor} onClose={() => setEditor(undefined)} onSaved={refresh} /> : null}
    {reporting ? <ReportReviewForm reviewId={reporting} onClose={() => setReporting(undefined)} /> : null}
    {deleting ? <ConfirmDialog
      tone="danger"
      title={t("reviews.deleteTitle")}
      description={t("reviews.deleteDescription")}
      confirmLabel={t(mutation.pending ? "common.deleting" : "common.confirmDelete")}
      cancelLabel={t("reviews.confirmBack")}
      busy={mutation.pending}
      onConfirm={async () => { await mutation.run(async () => { await hardwareApi.deleteReview(deleting); setDeleting(undefined); }); }}
      onCancel={() => setDeleting(undefined)}
    >
      <HardwareError error={mutation.error} />
    </ConfirmDialog> : null}
  </section>;
}
