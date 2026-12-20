"use client";

import { useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { StarRating } from "@/shared/components/ui/star-rating";
import { Link } from "@/shared/lib/i18n/navigation";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { categories, type Review } from "../types/hardware";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { HardwareEmpty, HardwareError, HardwareLoading, HardwarePagination, ovalPanel } from "./hardware-ui";
import { ReviewForm } from "./review-form";

const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/**
 * Profil > Donanım Değerlendirmelerim: oturum sahibinin kendi ürün değerlendirmeleri (`GET /hardware/reviews/mine`).
 * Yalnız kendi profilinde bağlanır; sunucu da yalnız çağıranın kayıtlarını döner. Düzenleme mevcut `ReviewForm` ve onay
 * akışını, silme ortak `ConfirmDialog`'u ve kayıt sürümünü (iyimser kilit) kullanır; ikisinden sonra liste yenilenir.
 */
export function MyHardwareReviews() {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const [page, setPage] = useState(0);
  const [editor, setEditor] = useState<Review>();
  const [deleting, setDeleting] = useState<Review>();
  const mine = useHardwareQuery(`my-reviews:${page}`, (signal) => hardwareApi.myReviews(page, signal));
  const mutation = useHardwareMutation(mine.reload);
  const items = mine.data?.items ?? [];

  async function remove(review: Review) {
    await mutation.run(async () => {
      await hardwareApi.deleteReview(review);
      setDeleting(undefined);
      // Sayfadaki son kayıt silindiyse boş sayfada kalma.
      if (items.length === 1 && page > 0) setPage(page - 1);
    });
  }

  function date(value: string) { return format.dateTime(new Date(value), { dateStyle: "medium" }); }

  function card(review: Review) {
    const product = review.product;
    const category = product && (categories as readonly string[]).includes(product.category) ? t(`categories.${product.category}`) : null;
    // Katalog kartıyla aynı ad kuralı: model markayla başlamıyorsa marka öne eklenir (bkz. spec-profile productName).
    const brand = product?.brandName;
    const name = product && brand && !product.productName.toLowerCase().startsWith(brand.toLowerCase()) ? `${brand} ${product.productName}` : product?.productName;
    const meta = category;
    return <li key={review.id} className={`${ovalPanel} p-5`}>
      <article>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <h3 className="font-display text-lg font-semibold">
              <Link href={{ pathname: "/hardware/[productId]", params: { productId: review.productId } }} className={`rounded-control break-words underline-offset-2 hover:underline ${focusRing}`}>
                {name ?? t("myReviews.productUnknown")}
              </Link>
            </h3>
            {meta ? <p className="mt-1 text-sm text-text-secondary">{meta}</p> : null}
          </div>
          <StarRating size="sm" value={review.rating} label={t("reviews.ratingLabel")} emptyText={t("reviews.noRating")} formatValue={(value) => t("reviews.ratingValue", { rating: value })} showText />
        </div>
        <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-7">{review.body}</p>
        <p className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-text-secondary">
          <span>{t("myReviews.createdAt", { date: date(review.createdAt) })}</span>
          {review.updatedAt !== review.createdAt ? <span>{t("myReviews.updatedAt", { date: date(review.updatedAt) })}</span> : null}
        </p>
        <div className="mt-4 flex flex-wrap items-center gap-2">
          {review.status === "VISIBLE"
            ? <button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setEditor(review)}>{t("common.edit")}</button>
            : <span className="text-sm text-warning">{t("reviews.hidden")}</span>}
          <button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setDeleting(review)}>{t("common.delete")}</button>
        </div>
      </article>
    </li>;
  }

  return <section aria-labelledby="my-hardware-reviews" className="space-y-5">
    <div>
      <h2 id="my-hardware-reviews" className="font-display text-2xl font-semibold">{t("myReviews.title")}</h2>
      <p className="mt-1 text-sm text-text-secondary">{t("myReviews.description")}</p>
    </div>
    {mine.loading ? <HardwareLoading /> : null}
    <HardwareError error={mine.error} retry={mine.reload} />
    {mine.data && items.length === 0 ? <HardwareEmpty title={t("myReviews.emptyTitle")} description={t("myReviews.emptyDescription")} /> : null}
    {items.length > 0 ? <ul className="space-y-4">{items.map(card)}</ul> : null}
    {mine.data ? <HardwarePagination page={page} totalPages={mine.data.totalPages} onPage={setPage} /> : null}
    {editor ? <ReviewForm productId={editor.productId} review={editor} onClose={() => setEditor(undefined)} onSaved={mine.reload} /> : null}
    {deleting ? <ConfirmDialog
      tone="danger"
      title={t("reviews.deleteTitle")}
      description={t("reviews.deleteDescription")}
      confirmLabel={t(mutation.pending ? "common.deleting" : "common.confirmDelete")}
      cancelLabel={t("reviews.confirmBack")}
      busy={mutation.pending}
      onConfirm={() => remove(deleting)}
      onCancel={() => setDeleting(undefined)}
    >
      <HardwareError error={mutation.error} />
    </ConfirmDialog> : null}
  </section>;
}
