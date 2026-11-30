"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { RecommendationShortcut } from "@/features/recommendation";
import { DeviceList } from "./device-list";
import { ExperienceHub } from "./experience-hub";
import { PerformanceLoading } from "./performance-ui";
import { PerformancePrivacy } from "./performance-privacy";
import { SessionHistory } from "./session-history";

export function PerformanceDashboard() {
  const t = useTranslations("Performance");
  const session = useRequireSession();
  const [revision, setRevision] = useState(0);
  const [showPrivate, setShowPrivate] = useState(false);
  if (session.status !== "authenticated") return <PerformanceLoading />;
  return <div key={session.me.accountId} className="space-y-8">
    <ExperienceHub accountId={session.me.accountId} />
    <section aria-labelledby="performance-devices">
      <h2 id="performance-devices" className="mb-4 font-display text-2xl font-semibold">{t("devices")}</h2>
      <DeviceList />
    </section>
    <div>
      <button type="button" aria-expanded={showPrivate} onClick={() => setShowPrivate((value) => !value)}
        className="inline-flex min-h-11 items-center rounded-control border border-control-border bg-surface px-4 py-2 text-sm font-semibold text-text-primary hover:bg-surface-elevated focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
        {t("privateRecords")}
      </button>
    </div>
    {showPrivate ? <div className="space-y-10">
      <SessionHistory key={revision} accountId={session.me.accountId} />
      <section aria-labelledby="performance-compatibility" className="space-y-3 rounded-panel border border-border bg-surface p-5 sm:p-6">
        <h2 id="performance-compatibility" className="font-display text-2xl font-semibold">{t("compatibilityAndRecommendations")}</h2>
        <RecommendationShortcut />
      </section>
      <PerformancePrivacy accountId={session.me.accountId} onDataChanged={() => setRevision((value) => value + 1)} />
    </div> : null}
  </div>;
}
