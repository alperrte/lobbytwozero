"use client";

import { useTranslations } from "next-intl";
import { useAuthors } from "../hooks/use-directory";
import { useResource } from "../hooks/use-resource";
import { fetchModerationHistory } from "../services/content-api";
import { DateText, ErrorState, SectionHeading, StatusBadge, panel, useAuthorLabel } from "./content-ui";

/**
 * Moderasyon geçmişi (CONT-15): yalnız `MODERATOR`/`ADMIN` görür ve uç da yalnız onlara açıktır. Kaldırma ve geri alma
 * kararları en yeniden eskiye listelenir; karar verenin adı User toplu ucundan okunur (silinmiş hesap User'a gönderilmez).
 * Bu ekranda karar düğmesi yoktur: karar admin-service aşamasındadır (backend'de yok).
 */
export function ModerationHistory({ contentId }: { contentId: string }) {
  const t = useTranslations("Content.moderation");
  const history = useResource(`moderation:${contentId}`, (signal) => fetchModerationHistory(contentId, signal));
  const actions = history.data ?? [];
  const actors = useAuthors(actions.map((action) => action.actorId));
  const actorLabel = useAuthorLabel();

  return (
    <section aria-labelledby="moderation-title" className={`${panel} p-4 sm:p-5`}>
      <SectionHeading id="moderation-title" icon="shield" title={t("title")} level="h2" />
      {history.loading ? (
        <p role="status" className="text-sm text-text-secondary">{t("loading")}</p>
      ) : history.error ? (
        <ErrorState error={history.error} retry={history.reload} />
      ) : actions.length === 0 ? (
        <p className="text-sm text-text-secondary">{t("empty")}</p>
      ) : (
        <ol className="space-y-3">
          {actions.map((action) => (
            <li key={action.id} className="rounded-panel border border-border bg-background/40 p-3 text-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="font-semibold text-text-primary">{t(`action.${action.action}`)}</span>
                <StatusBadge status={action.resultingStatus} />
              </div>
              <p className="mt-1.5 text-text-secondary">
                {t("by", {
                  actor: action.actorId ? actorLabel(actors(action.actorId)) : t("system"),
                  role: action.actorRole ? t(`role.${action.actorRole}`) : "—"
                })}
                {" · "}
                <DateText value={action.createdAt} />
              </p>
              {action.reason ? <p className="mt-2 whitespace-pre-line wrap-break-word text-text-primary">{action.reason}</p> : null}
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
