"use client";

import { PageNavigation } from "@/shared/components/ui/page-navigation";
import { useState } from "react";
import { useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import { Link } from "@/shared/lib/i18n/navigation";
import { usePerformanceQuery } from "../hooks/use-performance-query";
import { performanceApi } from "../services/performance-api";
import { ExperienceList } from "./experience-card";
import { control, PerformanceError } from "./performance-ui";

function Body({ gameId, accountId }: { gameId: string; accountId: string }) {
  const t = useTranslations("Performance.experiences");
  const [page, setPage] = useState(0);
  const result = usePerformanceQuery([accountId, gameId, page].join("|"), (signal) => performanceApi.experiences({ gameId, page }, signal));
  const data = result.data;
  return <div className="space-y-4">
    {result.loading && !data ? <div className="h-32 animate-pulse rounded-panel border border-border bg-surface-elevated motion-reduce:animate-none" aria-busy="true" aria-label={t("loading")} /> : null}
    {result.error ? <PerformanceError error={result.error} retry={result.reload} /> : null}
    {data ? <p className="text-sm text-text-secondary" role="status">{t("count", { count: data.totalElements })}</p> : null}
    {data && data.items.length === 0 ? <p className="rounded-panel border border-dashed border-border p-5 text-sm text-text-secondary">{t("gameEmpty")}</p> : null}
    {data?.items.length ? <ExperienceList items={data.items} /> : null}
    {data && (page > 0 || data.hasNext) ? <PageNavigation label={t("pagination")} previous={t("previous")} next={t("next")}
      className="flex gap-2" buttonClassName={control} hasPrevious={!(page === 0)} hasNext={!(!data.hasNext)}
      onPrevious={() => setPage(page - 1)} onNext={() => setPage(page + 1)} /> : null}
  </div>;
}

/** Oyun sayfasında o oyuna paylaşılmış performans deneyimleri. Keşif ucu oturum ister; misafire giriş bağlantısı gösterilir. */
export function GameExperiences({ gameId }: { gameId: string }) {
  const t = useTranslations("Performance.experiences");
  const session = useSession();
  return <section aria-labelledby="game-performance-experiences" className="mb-8 space-y-4">
    <div>
      <h3 id="game-performance-experiences" className="font-display text-xl font-semibold">{t("gameTitle")}</h3>
      <p className="mt-1 text-sm text-text-secondary">{t("gameHint")}</p>
    </div>
    {session.status === "loading" ? <div className="h-32 animate-pulse rounded-panel border border-border bg-surface-elevated motion-reduce:animate-none" aria-hidden="true" /> : null}
    {session.status === "guest" ? <p className="rounded-panel border border-dashed border-border p-5 text-sm text-text-secondary">
      {t("gameSignIn")} <Link href="/login" className="font-semibold text-brand-text hover:underline">{t("gameSignInLink")}</Link>
    </p> : null}
    {session.status === "authenticated" ? <Body key={session.me.accountId} gameId={gameId} accountId={session.me.accountId} /> : null}
  </section>;
}
