"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { StarRating } from "@/shared/components/ui/star-rating";
import { Link } from "@/shared/lib/i18n/navigation";
import { useReviewResource } from "../hooks/use-review-resource";
import { RATING_MAX } from "../schemas/review-schema";
import type { RatingResponse, RecommendationResponse } from "../types/review";
import { Panel, ReviewAlert, Skeleton, actionClass } from "./review-ui";

/**
 * Kullanıcının bu oyundaki kendi puanı ve tavsiyesi (SALT OKUNUR). Puan ve tavsiye yalnız "İnceleme yaz" sayfasındaki tek
 * formdan verilir/değiştirilir; burada bağımsız kaydetme düğmesi yoktur. Kayıt yokluğu (404) "henüz verilmedi" demektir.
 */
export function MyEvaluation({ gameId }: { gameId: string }) {
  const t = useTranslations("Review");
  const titleId = useId();
  const rating = useReviewResource<RatingResponse | null>({ kind: "ownRating", gameId });
  const recommendation = useReviewResource<RecommendationResponse | null>({ kind: "ownRecommendation", gameId });
  const loading = rating.data === undefined && !rating.error || recommendation.data === undefined && !recommendation.error;
  const error = rating.error ?? recommendation.error;
  const empty = rating.data === null && recommendation.data === null;
  return (
    <Panel title={t("game.mineTitle")} titleId={titleId} description={t("game.mineDescription")}>
      {loading ? <Skeleton className="h-16" /> : null}
      <ReviewAlert error={error} onRetry={() => { rating.reload(); recommendation.reload(); }} />
      {!loading && !error ? (
        <div className="space-y-4">
          {empty ? <p className="text-sm text-text-secondary">{t("game.mineNone")}</p> : (
            <dl className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1">
                <dt className="text-xs font-medium uppercase tracking-wide text-text-secondary">{t("rating.title")}</dt>
                <dd>
                  <StarRating
                    value={rating.data?.rating ?? null}
                    max={RATING_MAX}
                    size="sm"
                    showText
                    label={t("rating.label")}
                    emptyText={t("rating.none")}
                    formatValue={(value) => t("rating.value", { value, max: RATING_MAX })}
                  />
                </dd>
              </div>
              <div className="space-y-1">
                <dt className="text-xs font-medium uppercase tracking-wide text-text-secondary">{t("recommendation.title")}</dt>
                <dd className="text-sm">
                  {recommendation.data ? t(recommendation.data.recommended ? "recommendation.savedYes" : "recommendation.savedNo") : t("recommendation.none")}
                </dd>
              </div>
            </dl>
          )}
          <Link href={{ pathname: "/reviews/games/[gameId]/write", params: { gameId } }} className={actionClass("secondary")}>
            {t(empty ? "game.mineGive" : "game.mineEdit")}
          </Link>
        </div>
      ) : null}
    </Panel>
  );
}
