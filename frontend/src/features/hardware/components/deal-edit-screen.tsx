"use client";
import { useTranslations } from "next-intl";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { DealEditForm } from "./deal-form";
import { panel, HardwareEmpty, HardwareError, HardwareHeading, HardwareLoading } from "./hardware-ui";

/** Kampanya düzenle: popup değil tam sayfa; kaydedince ya da vazgeçince gönderi sayfasına döner. */
export function DealEditScreen({ postId }: { postId: string }) {
  const t = useTranslations("Hardware");
  const router = useRouter();
  const result = useHardwareQuery(`deal:${postId}`, (signal) => hardwareApi.dealPost(postId, signal));
  const post = result.data;
  const back = () => router.push({ pathname: "/hardware/campaigns/[dealId]", params: { dealId: postId } });
  return <>
    <nav aria-label={t("common.breadcrumb")} className="mb-5 flex flex-wrap items-center gap-2 text-sm text-text-secondary">
      <Link className="hover:text-text-primary" href="/hardware">{t("catalog.title")}</Link>
      <span aria-hidden="true">/</span>
      <Link className="hover:text-text-primary" href="/hardware/campaigns">{t("campaigns.title")}</Link>
      <span aria-hidden="true">/</span>
      <Link className="min-w-0 max-w-64 truncate hover:text-text-primary" href={{ pathname: "/hardware/campaigns/[dealId]", params: { dealId: postId } }}>{post?.title ?? t("deals.detail")}</Link>
      <span aria-hidden="true">/</span>
      <span aria-current="page" className="text-text-primary">{t("deals.form.editTitle")}</span>
    </nav>
    {result.loading && !post ? <HardwareLoading /> : null}
    <HardwareError error={result.error} retry={result.reload} messages={{ 404: { title: t("deals.errors.goneTitle"), description: t("deals.errors.goneDescription") } }} />
    {post && !post.mine ? <HardwareEmpty title={t("deals.errors.goneTitle")} description={t("deals.errors.goneDescription")} /> : null}
    {post?.mine ? <>
      <HardwareHeading wide title={t("deals.form.editTitle")} />
      <section className={`${panel} min-w-0 p-5 sm:p-6`} aria-label={t("deals.form.editTitle")}>
        <DealEditForm post={post} onClose={back} onSaved={() => undefined} />
      </section>
    </> : null}
  </>;
}
