"use client";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { DealCreateForm } from "./deal-form";
import { panel, HardwareHeading, HardwareLoading } from "./hardware-ui";

/** Kampanya paylaş: popup değil tam sayfa form; breadcrumb ile listeye dönülür. Taslak tarayıcıda saklanır. */
export function DealCreateScreen() {
  const t = useTranslations("Hardware");
  const router = useRouter();
  const session = useRequireSession();
  const back = () => router.push("/hardware/campaigns");
  if (session.status !== "authenticated") return session.status === "loading" ? <HardwareLoading /> : null;
  return <>
    <nav aria-label={t("common.breadcrumb")} className="mb-5 flex flex-wrap items-center gap-2 text-sm text-text-secondary">
      <Link className="hover:text-text-primary" href="/hardware">{t("catalog.title")}</Link>
      <span aria-hidden="true">/</span>
      <Link className="font-medium text-text-primary hover:text-brand-text" href="/hardware/campaigns">{t("campaigns.title")}</Link>
      <span aria-hidden="true">/</span>
      <span aria-current="page" className="break-words text-text-primary">{t("deals.form.createTitle")}</span>
    </nav>
    <HardwareHeading wide title={t("deals.form.createTitle")} description={t("deals.createDescription")} />
    <section className={`${panel} min-w-0 p-5 sm:p-6`} aria-label={t("deals.form.createTitle")}>
      <DealCreateForm onCancel={back} onSaved={back} />
    </section>
  </>;
}
