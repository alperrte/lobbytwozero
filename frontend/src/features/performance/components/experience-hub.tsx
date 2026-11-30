"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { ExperienceFeed } from "./experience-feed";
import { ExperienceShare } from "./experience-share";
import { PerformanceError } from "./performance-ui";
import { useComputers } from "./use-computers";

const primary = "inline-flex min-h-11 items-center justify-center gap-2 rounded-control border border-primary bg-primary px-5 py-2 text-sm font-semibold text-primary-foreground hover:bg-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/** Performans ana sayfası: oyuncuların paylaştığı oyun performans deneyimleri ve yeni paylaşım. Kendi paylaşımların profilde yönetilir. */
export function ExperienceHub({ accountId }: { accountId: string }) {
  const t = useTranslations("Performance.experiences");
  const [revision, setRevision] = useState(0);
  const [sharing, setSharing] = useState(false);
  const [published, setPublished] = useState(false);
  const { computers, loading, error, retry } = useComputers(accountId);
  return <div className="@container min-w-0 space-y-5">
    <header className="flex flex-wrap items-center gap-x-4 gap-y-3">
      <span className="inline-flex size-11 shrink-0 items-center justify-center rounded-control border border-border bg-surface text-primary"><Icon name="chart" className="size-5" /></span>
      <div className="min-w-0 flex-1">
        <h1 className="font-display text-2xl font-semibold leading-tight sm:text-3xl">{t("pageTitle")}</h1>
        <p className="text-sm text-text-secondary">{t("pageDescription")}</p>
      </div>
      {!sharing ? <button type="button" className={`${primary} w-full sm:w-auto`} onClick={() => { setSharing(true); setPublished(false); }}><Icon name="plus" className="size-4" />{t("shareAction")}</button> : null}
    </header>
    {published ? <p role="status" className="text-sm font-medium text-success-text">{t("published")} <Link href="/profile" className="font-semibold text-brand-text hover:underline">{t("manageInProfile")}</Link></p> : null}
    <PerformanceError error={error} retry={retry} />
    {sharing ? <ExperienceShare accountId={accountId} computers={computers} computersLoading={loading} computersUnavailable={Boolean(error)} onClose={() => setSharing(false)}
      onPublished={() => { setSharing(false); setPublished(true); setRevision((value) => value + 1); }} /> : null}
    {!sharing ? <ExperienceFeed accountId={accountId} computers={computers} computersLoading={loading} computersUnavailable={Boolean(error)} revision={revision} /> : null}
  </div>;
}
