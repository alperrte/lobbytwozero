"use client";

import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { PanelCard } from "./panel-card";

const settingsLinkClass = buttonClass("secondary", "md", "mt-3 w-full");

/** Sosyal gizlilik ayarları user-service'e aittir; hesap ayarları sayfasına yönlendirir. */
export function PrivacyCard() {
  const t = useTranslations("Social.privacy");
  return (
    <section className="flex items-start gap-4 rounded-panel border border-border bg-surface p-4 sm:p-5">
      <Icon name="shield" className="mt-0.5 size-6 shrink-0 text-text-secondary" />
      <div className="min-w-0 flex-1">
        <h2 className="font-display text-base font-semibold text-text-primary">{t("title")}</h2>
        <p className="mt-1 text-sm text-text-secondary">{t("body")}</p>
        <Link href="/profile/settings" className={settingsLinkClass}>
          {t("open")}
          <Icon name="arrowRight" className="size-4 rtl:rotate-180" />
        </Link>
      </div>
    </section>
  );
}

const blockingRules: ReadonlyArray<{ icon: IconName; title: string; body: string }> = [
  { icon: "userPlus", title: "requestsTitle", body: "requestsBody" },
  { icon: "message", title: "messagesTitle", body: "messagesBody" },
  { icon: "gamepad", title: "lfpTitle", body: "lfpBody" }
];

/** "Engelleme nasıl çalışır?": engelin etkilerini işlem yapmadan önce açıkça anlatır. */
export function BlockingInfoPanel() {
  const t = useTranslations("Social.howBlocking");
  const privacy = useTranslations("Social.privacy");
  return (
    <PanelCard icon="info" title={t("title")}>
      <p className="text-sm leading-relaxed text-text-secondary">{t("intro")}</p>
      <ul className="mt-4 space-y-2.5">
        {blockingRules.map((rule) => (
          <li key={rule.title} className="flex gap-3.5 rounded-panel border border-border bg-surface-elevated/50 p-3.5">
            <Icon name={rule.icon} className="mt-0.5 size-6 shrink-0 text-brand-text" />
            <div>
              <h3 className="text-sm font-semibold text-text-primary">{t(rule.title)}</h3>
              <p className="mt-0.5 text-sm text-text-secondary">{t(rule.body)}</p>
            </div>
          </li>
        ))}
      </ul>
      <div className="mt-4 flex items-start gap-3 border-t border-border pt-4">
        <Icon name="settings" className="mt-0.5 size-5 shrink-0 text-text-secondary" />
        <div>
          <p className="text-sm font-semibold text-text-primary">{t("privacyTitle")}</p>
          <p className="mt-0.5 text-sm text-text-secondary">{t("privacyBody")}</p>
          <Link href="/profile/settings" className={settingsLinkClass}>
            {privacy("open")}
            <Icon name="arrowRight" className="size-4 rtl:rotate-180" />
          </Link>
        </div>
      </div>
    </PanelCard>
  );
}
