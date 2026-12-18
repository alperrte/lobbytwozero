"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { ExperienceFeed } from "./experience-feed";
import { ExperienceShare } from "./experience-share";

/**
 * Performans ana sayfası: oyuncuların paylaştığı oyun performans deneyimleri ve yeni paylaşım. Görünür başlık yoktur
 * (başlık `sr-only`); "Deneyim paylaş" eylemi akışın araç çubuğundadır. Kendi paylaşımların profilde yönetilir.
 */
export function ExperienceHub({ accountId }: { accountId: string }) {
  const t = useTranslations("Performance.experiences");
  const [revision, setRevision] = useState(0);
  const [sharing, setSharing] = useState(false);
  const [published, setPublished] = useState(false);
  return <div className="@container min-w-0 space-y-5">
    <h1 className="sr-only">{t("pageTitle")}</h1>
    {published ? <p role="status" className="text-sm font-medium text-success-text">{t("published")} <Link href="/profile" className="font-semibold text-brand-text hover:underline">{t("manageInProfile")}</Link></p> : null}
    {sharing ? <ExperienceShare accountId={accountId} onClose={() => setSharing(false)}
      onPublished={() => { setSharing(false); setPublished(true); setRevision((value) => value + 1); }} /> : null}
    {!sharing ? <ExperienceFeed accountId={accountId} revision={revision} onShare={() => { setSharing(true); setPublished(false); }} /> : null}
  </div>;
}
