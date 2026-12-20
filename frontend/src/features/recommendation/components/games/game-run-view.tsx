"use client";

import { useState } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { Link } from "@/shared/lib/i18n/navigation";
import { useCatalogTerms, useGameCards, useGameMetadata } from "../../hooks/use-enrichment";
import { useItemFeedback } from "../../hooks/use-item-feedback";
import { useLabels } from "../../hooks/use-labels";
import { toGameViews } from "../../services/adapters";
import type { RecommendationRun } from "../../types/recommendation";
import { LimitationsNotice, RecommendationEmpty } from "../recommendation-ui";
import { FeedbackActions } from "./feedback-actions";
import { GameRecommendationCard } from "./game-recommendation-card";

const PAGE = 12;

/** Çalışmada kullanılan tür/platform filtrelerinin katalogdaki adları; filtresiz çalışmada boş dizi. */
export function useRunFilterLabels() {
  const genres = useCatalogTerms("GENRE");
  const platforms = useCatalogTerms("PLATFORM");
  const labels = useLabels();
  return (run: Pick<RecommendationRun, "genre" | "platform">) => [
    run.genre ? labels.term(genres.data, run.genre) : null,
    run.platform ? labels.term(platforms.data, run.platform) : null
  ].filter((entry): entry is string => entry !== null);
}

/** Çalışmanın üst bilgisi: oluşturulma zamanı, kullanılan filtreler ve (varsa) sonucun sınırları küçük katlanır not olarak. */
export function RunMeta({ run }: { run: RecommendationRun }) {
  const t = useTranslations("Recommendation.games");
  const format = useFormatter();
  const filters = useRunFilterLabels()(run);
  return <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-text-secondary">
    <span>{t("createdAt", { date: format.dateTime(new Date(run.createdAt), { dateStyle: "medium", timeStyle: "short" }) })}</span>
    <span>{filters.length ? t("filtersUsed", { filters: filters.join(", ") }) : t("noFilters")}</span>
    <LimitationsNotice codes={run.limitations} />
  </div>;
}

/**
 * Bir öneri çalışmasının oyun listesi. Kartlar istemci tarafında 12'şer açılır; geri bildirim yalnız görünen öğeler için okunur
 * (toplu okuma ucu yok; okuma kotası korunur). `fresh`: az önce üretildi, geri bildirim yok (okuma atılmaz).
 */
export function GameRunView({ run, fresh = false }: { run: RecommendationRun; fresh?: boolean }) {
  const t = useTranslations("Recommendation.games");
  const feedbackText = useTranslations("Recommendation.feedback");
  const [visible, setVisible] = useState(PAGE);
  const shown = run.items.slice(0, visible);
  const ids = shown.map((item) => item.gameId);
  const cards = useGameCards(ids);
  const metadata = useGameMetadata(ids);
  const genres = useCatalogTerms("GENRE");
  const labels = useLabels();
  const feedback = useItemFeedback(run.runId, shown.map((item) => item.itemId), fresh);
  const views = toGameViews(shown, cards, metadata.data);

  if (run.status === "EMPTY" || run.items.length === 0) {
    return <RecommendationEmpty icon="gamepad" title={t("emptyRunTitle")} description={t("emptyRunDescription")}>
      <Link href="/profile/edit" className={ovalButtonClass({ variant: "secondary" })}>{t("editProfile")}</Link>
    </RecommendationEmpty>;
  }

  return <div className="space-y-5">
    {cards.failed ? <p className="text-sm text-text-secondary">{t("detailsUnavailable")}</p> : null}
    <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-label={t("listLabel")}>
      {views.map((view) => {
        const title = view.card?.title ?? t("unknownTitle");
        const problem = feedback.problem?.itemId === view.item.itemId ? feedback.problem : undefined;
        return <li key={view.item.itemId} className="min-w-0">
          <GameRecommendationCard view={view} genreLabel={(code) => labels.term(genres.data, code)} footer={<div className="space-y-2">
            <FeedbackActions gameTitle={title} entry={feedback.entryOf(view.item.itemId)} pending={!!feedback.pending[view.item.itemId]} onSelect={(value) => void feedback.submit(view.item.itemId, value)} />
            {problem ? <p role="alert" className="text-xs leading-5 text-brand-text">{feedbackText(problem.kind === "conflict" ? "conflict" : "failed")}</p> : null}
          </div>} />
        </li>;
      })}
    </ul>
    {visible < run.items.length
      ? <div className="flex justify-center"><button type="button" className={ovalButtonClass({ variant: "secondary" })} onClick={() => setVisible((count) => count + PAGE)}>{t("showMore", { count: Math.min(PAGE, run.items.length - visible) })}</button></div>
      : null}
  </div>;
}
