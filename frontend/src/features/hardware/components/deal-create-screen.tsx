"use client";
import { useTranslations } from "next-intl";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { DealCreateForm } from "./deal-form";
import { panel, HardwareHeading } from "./hardware-ui";

/** Kampanya paylaş: popup değil tam sayfa form; breadcrumb ile listeye dönülür. Taslak tarayıcıda saklanır. */
export function DealCreateScreen() {
  const t = useTranslations("Hardware");
  const router = useRouter();
  const back = () => router.push("/hardware/campaigns");
  return <>
    <nav aria-label={t("common.breadcrumb")} className="mb-5 flex flex-wrap items-center gap-2 text-sm text-text-secondary">
      <Link className="hover:text-text-primary" href="/hardware">{t("catalog.title")}</Link>
      <span aria-hidden="true">/</span>
      <Link className="font-medium text-text-primary hover:text-brand-text" href="/hardware/campaigns">{t("campaigns.title")}</Link>
      <span aria-hidden="true">/</span>
      <span aria-current="page" className="break-words text-text-primary">{t("deals.form.createTitle")}</span>
    </nav>
    <HardwareHeading title={t("deals.form.createTitle")} description={t("deals.createDescription")} />
    <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_17rem]">
      <section className={`${panel} min-w-0 p-5 sm:p-6`} aria-label={t("deals.form.createTitle")}>
        <DealCreateForm onCancel={back} onSaved={back} />
      </section>
      <aside className={`${panel} p-5`}>
        <h2 className="font-display text-lg font-semibold">{t("campaigns.aboutTitle")}</h2>
        <p className="mt-3 text-sm leading-6 text-text-secondary">{t("deals.notice")}</p>
      </aside>
    </div>
  </>;
}
