"use client";

import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { useReviewResource } from "../hooks/use-review-resource";
import type { GameReviewStatistics, ReviewResponse } from "../types/review";
import { FeaturedReviews } from "./featured-reviews";
import { GameHeader } from "./game-header";
import { MyEvaluation } from "./my-evaluation";
import { ReviewBoundary } from "./review-boundary";
import { ReviewAlert, Skeleton, actionClass, focusRing } from "./review-ui";
import { StatisticsOverview } from "./statistics-view";

/**
 * Oyun bazlı çalışma ekranı: üstte özet sayılar, ortada kullanıcının kendi puanı ve tavsiyesi (salt okunur özet; verme/değiştirme
 * "İnceleme yaz" sayfasındaki tek formdadır), altta öne çıkan incelemeler.
 */
export function ReviewGamePage({ gameId }: { gameId: string }) {
  return (
    <ReviewBoundary>
      <GameWorkspace gameId={gameId} />
    </ReviewBoundary>
  );
}

function GameWorkspace({ gameId }: { gameId: string }) {
  const t = useTranslations("Review");
  const stats = useReviewResource<GameReviewStatistics>({ kind: "statistics", gameId });
  // Kullanıcının bu oyunda görünür incelemesi varsa "yaz" yerine "incelemeni aç" sunulur (yoksa/okunamazsa yazma bağlantısı).
  const mine = useReviewResource<ReviewResponse | null>({ kind: "ownReview", gameId });
  return (
    <>
      <nav aria-label={t("breadcrumb")} className="text-sm">
        <Link href="/reviews" className={`rounded-control text-text-secondary underline-offset-2 hover:text-text-primary hover:underline ${focusRing}`}>{t("hub.title")}</Link>
      </nav>

      <GameHeader gameId={gameId}>
        {mine.data ? (
          <Link href={{ pathname: "/reviews/[reviewId]", params: { reviewId: mine.data.id } }} className={actionClass("primary")}>{t("game.openMine")}</Link>
        ) : (
          <Link href={{ pathname: "/reviews/games/[gameId]/write", params: { gameId } }} className={actionClass("primary")}>{t("game.write")}</Link>
        )}
        <Link href={{ pathname: "/reviews/games/[gameId]/statistics", params: { gameId } }} className={actionClass("secondary")}>{t("game.statistics")}</Link>
      </GameHeader>

      <section aria-label={t("game.overview")} className="space-y-3">
        {stats.data ? <StatisticsOverview stats={stats.data} /> : null}
        {stats.loading && !stats.data ? (
          <div role="status" aria-label={t("loading")} className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <span className="sr-only">{t("loading")}</span>
            {[0, 1, 2, 3].map((key) => <Skeleton key={key} className="h-28" />)}
          </div>
        ) : null}
        <ReviewAlert error={stats.error} onRetry={stats.reload} />
      </section>

      <MyEvaluation gameId={gameId} />

      <FeaturedReviews gameId={gameId} />
    </>
  );
}
