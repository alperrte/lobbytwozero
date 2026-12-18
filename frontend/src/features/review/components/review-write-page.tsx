"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { StarRating } from "@/shared/components/ui/star-rating";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { useReviewAction } from "../hooks/use-review-action";
import { useRetryCountdown } from "../hooks/use-retry-countdown";
import { useReviewResource } from "../hooks/use-review-resource";
import { RATING_MAX } from "../schemas/review-schema";
import { reviewMutations } from "../services/review-api";
import { describeReviewError, retryAfterOf } from "../services/review-errors";
import { formatAverage, formatCount } from "../services/format";
import type { RatingResponse, RatingSummary, RecommendationResponse, ReviewErrorContext, ReviewResponse } from "../types/review";
import { GameHeader } from "./game-header";
import { RecommendationPicker } from "./recommendation-picker";
import { ReviewBoundary } from "./review-boundary";
import { ReviewForm } from "./review-form";
import { Panel, ReviewAlert, Skeleton, actionClass, focusRing } from "./review-ui";

/**
 * Değerlendirme yazma: puan (0,5 adımlı 10 yıldız), tavsiye ve inceleme metni TEK formdan, TEK düğmeyle gönderilir. Üçü de
 * isteğe bağlıdır, en az biri dolu olmalıdır. Sunucuda üç ayrı ve birbirinden bağımsız kayıt olarak durur (REV-11): yalnız
 * değişen/dolu alanlar sırayla yazılır, başarılı adım tekrar gönderilmez. Hatada girdi korunur; kullanıcının bu oyunda zaten
 * görünür incelemesi varsa metin alanı yerine mevcut incelemeye bağlantı sunulur (puan ve tavsiye yine buradan güncellenir).
 */
export function ReviewWritePage({ gameId }: { gameId: string }) {
  return (
    <ReviewBoundary>
      <WriteWorkspace gameId={gameId} />
    </ReviewBoundary>
  );
}

type Step = "rating" | "recommendation" | "review";
const stepContext: Record<Step, ReviewErrorContext> = { rating: "rating", recommendation: "recommendation", review: "create" };

function WriteWorkspace({ gameId }: { gameId: string }) {
  const t = useTranslations("Review");
  const locale = useLocale();
  const summary = useReviewResource<RatingSummary>({ kind: "ratingSummary", gameId });
  const existing = useReviewResource<ReviewResponse | null>({ kind: "ownReview", gameId });
  const ownRating = useReviewResource<RatingResponse | null>({ kind: "ownRating", gameId });
  const ownRecommendation = useReviewResource<RecommendationResponse | null>({ kind: "ownRecommendation", gameId });
  const average = summary.data ? formatAverage(summary.data.averageRating, locale) : null;
  const ready = existing.data !== undefined && ownRating.data !== undefined && ownRecommendation.data !== undefined;
  const loadError = existing.error ?? ownRating.error ?? ownRecommendation.error;
  const reloadAll = () => { existing.reload(); ownRating.reload(); ownRecommendation.reload(); };

  return (
    <>
      <nav aria-label={t("breadcrumb")} className="flex flex-wrap gap-x-2 text-sm text-text-secondary">
        <Link href="/reviews" className={`rounded-control underline-offset-2 hover:text-text-primary hover:underline ${focusRing}`}>{t("hub.title")}</Link>
        <span aria-hidden="true">/</span>
        <Link href={{ pathname: "/reviews/games/[gameId]", params: { gameId } }} className={`rounded-control underline-offset-2 hover:text-text-primary hover:underline ${focusRing}`}>{t("game.reviewsLink")}</Link>
      </nav>

      <GameHeader gameId={gameId} heading="p" />
      {summary.data ? (
        <p className="text-sm text-text-secondary">
          {average ? t("write.summary", { average, count: formatCount(summary.data.ratingCount, locale) }) : t("write.summaryNone")}
        </p>
      ) : null}

      <header className="space-y-2">
        <h1 className="font-display text-3xl font-semibold text-balance">{t("write.title")}</h1>
        <p className="max-w-prose text-sm leading-6 text-text-secondary">{t("write.description")}</p>
      </header>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <Panel>
          {!ready && !loadError ? <Skeleton className="h-64" /> : null}
          <ReviewAlert error={loadError} onRetry={reloadAll} />
          {ready ? (
            <EvaluationForm
              gameId={gameId}
              mine={existing.data ?? null}
              initialRating={ownRating.data?.rating ?? null}
              initialRecommendation={ownRecommendation.data?.recommended ?? null}
              onConflict={existing.reload}
            />
          ) : null}
        </Panel>

        <aside aria-label={t("write.asideTitle")} className="h-fit space-y-3 rounded-panel border border-border bg-surface p-5 text-sm leading-6 text-text-secondary">
          <h2 className="font-display text-base font-semibold text-text-primary">{t("write.asideTitle")}</h2>
          <p>{t("write.asideOptional")}</p>
          <p>{t("write.asideDelete")}</p>
          <p>{t("write.asidePlain")}</p>
        </aside>
      </div>
    </>
  );
}

function EvaluationForm({ gameId, mine, initialRating, initialRecommendation, onConflict }: { gameId: string; mine: ReviewResponse | null; initialRating: number | null; initialRecommendation: boolean | null; onConflict: () => void }) {
  const t = useTranslations("Review");
  const router = useRouter();
  const action = useReviewAction();
  const countdown = useRetryCountdown();
  const [rating, setRating] = useState<number | null>(initialRating);
  const [recommended, setRecommended] = useState<boolean | null>(initialRecommendation);
  const [body, setBody] = useState("");
  // Sunucuda kayıtlı değerler: başarılı bir adım hata sonrası yeniden gönderilmez.
  const [saved, setSaved] = useState({ rating: initialRating, recommended: initialRecommendation });
  const [failedStep, setFailedStep] = useState<Step>();
  const [nothing, setNothing] = useState(false);
  const [partial, setPartial] = useState(false);
  const formatRating = (value: number) => t("rating.value", { value, max: RATING_MAX });
  const wantsReview = !mine && body.trim().length > 0;

  function touched() {
    action.clearError();
    setFailedStep(undefined);
    setNothing(false);
  }

  async function submit() {
    const pendingRating = rating !== null && rating !== saved.rating;
    const pendingRecommendation = recommended !== null && recommended !== saved.recommended;
    if (!pendingRating && !pendingRecommendation && !wantsReview) {
      setNothing(true);
      return;
    }
    setNothing(false);
    setFailedStep(undefined);
    let wroteSomething = false;
    const steps: { step: Step; needed: boolean; run: (signal: AbortSignal) => Promise<unknown>; done: () => void }[] = [
      { step: "rating", needed: pendingRating, run: (signal) => reviewMutations.rate(gameId, rating as number, signal), done: () => setSaved((current) => ({ ...current, rating })) },
      { step: "recommendation", needed: pendingRecommendation, run: (signal) => reviewMutations.recommend(gameId, recommended as boolean, signal), done: () => setSaved((current) => ({ ...current, recommended })) },
      { step: "review", needed: wantsReview, run: (signal) => reviewMutations.createReview(gameId, body, signal), done: () => undefined }
    ];
    for (const entry of steps) {
      if (!entry.needed) continue;
      const result = await action.run(entry.run);
      if (!result) return;
      if (!result.ok) {
        setFailedStep(entry.step);
        setPartial(wroteSomething);
        const wait = retryAfterOf(result.error);
        if (wait) {
          // Kota mesajı geri sayımla gösterilir; süre dolunca eski hata kutusu tekrar çıkmaz. Otomatik yeniden deneme yoktur.
          countdown.start(wait);
          action.clearError();
          return;
        }
        // Başka sekmede/istekte inceleme oluşmuş olabilir: gerçek durumu sunucudan oku (taslak metin korunur).
        if (entry.step === "review" && describeReviewError(result.error, "create").key === "409create") onConflict();
        return;
      }
      entry.done();
      wroteSomething = true;
      if (entry.step === "review") {
        router.push({ pathname: "/reviews/[reviewId]", params: { reviewId: (result.data as ReviewResponse).id } });
        return;
      }
    }
    router.push({ pathname: "/reviews/games/[gameId]", params: { gameId } });
  }

  return (
    <ReviewForm
      value={body}
      onChange={(value) => {
        setBody(value);
        touched();
      }}
      onSubmit={submit}
      pending={action.pending}
      optional
      hideBody={Boolean(mine) && body.trim().length === 0}
      label={t("form.optionalLabel")}
      submitLabel={t("write.submit")}
      pendingLabel={t("saving")}
      disabledReason={countdown.remaining > 0 ? t("like.wait", { seconds: countdown.remaining }) : undefined}
      before={
        <>
          <section aria-labelledby={`${gameId}-rating`} className="space-y-2">
            <h2 id={`${gameId}-rating`} className="text-sm font-semibold">{t("rating.title")}</h2>
            <p className="text-sm text-text-secondary">{t("rating.description")}</p>
            <StarRating
              value={rating}
              onChange={(value) => {
                setRating(value);
                touched();
              }}
              allowHalf
              max={RATING_MAX}
              disabled={action.pending}
              label={t("rating.label")}
              emptyText={t("rating.none")}
              formatValue={(value) => formatRating(value)}
              clearLabel={t("rating.clear")}
            />
          </section>
          <section aria-labelledby={`${gameId}-recommendation`} className="space-y-2">
            <h2 id={`${gameId}-recommendation`} className="text-sm font-semibold">{t("recommendation.title")}</h2>
            <p className="text-sm text-text-secondary">{t("recommendation.description")}</p>
            <RecommendationPicker
              value={recommended}
              disabled={action.pending}
              label={t("recommendation.label")}
              positiveLabel={t("recommendation.yes")}
              negativeLabel={t("recommendation.no")}
              onChange={(value) => {
                setRecommended(value);
                touched();
              }}
            />
          </section>
          {mine ? (
            <div className="space-y-3 rounded-xl border border-border bg-surface-elevated p-4">
              <p role="status" className="text-sm font-semibold">{t("write.alreadyHave")}</p>
              <p className="text-sm text-text-secondary">{t("write.duplicateHint")}</p>
              <Link href={{ pathname: "/reviews/[reviewId]", params: { reviewId: mine.id } }} className={actionClass("secondary")}>{t("write.foundMine")}</Link>
              {body.trim().length > 0 ? <p className="text-sm text-text-secondary">{t("write.draftKept")}</p> : null}
            </div>
          ) : null}
        </>
      }
    >
      {nothing ? <p role="alert" className="text-sm text-brand-text">{t("write.needOne")}</p> : null}
      {partial && failedStep ? <p role="status" className="text-sm text-text-secondary">{t("write.partial")}</p> : null}
      {action.error ? <ReviewAlert error={action.error} context={stepContext[failedStep ?? "review"]} /> : null}
    </ReviewForm>
  );
}
