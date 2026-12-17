"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { AccountAgeSection, AccountDeletionSection, AccountSecuritySection, useRequireSession } from "@/features/auth";
import { Link } from "@/shared/lib/i18n/navigation";
import { useRemote, type Remote } from "../hooks/use-remote";
import { getConsents, getLinkedSteam, getPreferences, getPrivacy } from "../services/settings-api";
import type { Consents, LinkedSteam, Preferences, PrivacySettings } from "../types/settings.types";
import { ConsentsSection } from "./consents-section";
import { PreferencesSection } from "./preferences-section";
import { PrivacySection } from "./privacy-section";
import { RemoteBody } from "./remote-section";
import { sectionSlug, type SectionKey } from "./section-slugs";
import {
  BackLabel,
  backButtonClass,
  crumbLinkClass,
  SettingsBreadcrumb,
  SettingsCard,
  SettingsHeader,
  SettingsNav,
  StatusChip,
  useActiveSection,
  useHashTarget,
  type SettingsNavGroup
} from "./settings-layout";
import { SteamSection } from "./steam-section";

/** Sayfadaki bölümler, menü ve sayfa sırasıyla. Adresteki çapası dile göre `sectionSlug` ile kurulur (`#gizlilik` / `#privacy`). */
const SECTIONS = ["privacy", "consents", "preferences", "steam", "security", "age", "deletion"] as const satisfies readonly SectionKey[];

/**
 * Hesap ayarları: gizlilik, rızalar, hesap tercihleri, Steam görünürlüğü, güvenlik, yaş doğrulaması ve hesap silme. Üstte
 * hesabın özeti (tıklanınca ilgili bölüme gider), solda simgeli bölüm menüsü vardır. Her bölüm kendi ucundan bağımsız okunur;
 * birinin hatası diğerlerini bozmaz. Oturum doğrulanmadan hiçbir istek atılmaz (misafir girişe yönlendirilir).
 */
export function AccountSettings() {
  const session = useRequireSession();
  const enabled = session.status === "authenticated";
  const t = useTranslations("AccountSettings");
  const locale = useLocale();
  const slug = (key: SectionKey) => sectionSlug(key, locale);
  const privacy = useRemote(enabled ? "privacy" : null, getPrivacy);
  const preferences = useRemote(enabled ? "preferences" : null, getPreferences);
  const consents = useRemote(enabled ? "consents" : null, getConsents);
  const steam = useRemote(enabled ? "steam" : null, getLinkedSteam);
  const active = useActiveSection(SECTIONS.map(slug));
  useHashTarget(locale);
  // Silme bölümü hesap türünü kendi okur; güvenlik ayarı değişince yeniden kurulur.
  const [securityVersion, setSecurityVersion] = useState(0);

  if (!enabled) {
    return (
      <p role="status" className="text-text-secondary">
        {t("loading")}
      </p>
    );
  }

  const groups: SettingsNavGroup[] = [
    {
      id: "profile",
      label: t("groups.profile"),
      items: [
        { id: slug("privacy"), label: t("privacy.title"), icon: "eye" },
        { id: slug("consents"), label: t("consents.title"), icon: "sparkles" }
      ]
    },
    {
      id: "account",
      label: t("groups.account"),
      items: [
        { id: slug("preferences"), label: t("preferences.title"), icon: "settings" },
        { id: slug("steam"), label: t("steam.title"), icon: "gamepad" }
      ]
    },
    {
      id: "protection",
      label: t("groups.protection"),
      items: [
        { id: slug("security"), label: t("security.title"), icon: "shield" },
        { id: slug("age"), label: t("age.title"), icon: "calendar" }
      ]
    },
    {
      id: "danger",
      label: t("groups.danger"),
      items: [{ id: slug("deletion"), label: t("deletion.title"), icon: "trash", tone: "danger" }]
    }
  ];

  return (
    // `ltz-rounded`: ekibin ortak oval görünümü (globals.css); köşeleri büyütür, tıklanabilir öğelere el imleci verir.
    <div className="ltz-rounded flex flex-col gap-6">
      <SettingsHeader
        breadcrumb={
          <SettingsBreadcrumb
            label={t("breadcrumb")}
            parent={
              <Link href="/profile" className={crumbLinkClass}>
                {t("profileCrumb")}
              </Link>
            }
            current={t("title")}
          />
        }
        back={
          <Link href="/profile" className={backButtonClass}>
            <BackLabel>{t("back")}</BackLabel>
          </Link>
        }
        icon="settings"
        title={t("title")}
        description={t("description")}
      >
        <SettingsSummary privacy={privacy} preferences={preferences} consents={consents} steam={steam} />
      </SettingsHeader>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-[15rem_minmax(0,1fr)]">
        <SettingsNav label={t("navLabel")} groups={groups} active={active} />

        <div className="flex min-w-0 flex-col gap-6">
          <SettingsCard id={slug("privacy")} icon="eye" title={t("privacy.title")}>
            <RemoteBody remote={privacy}>
              {(data) => <PrivacySection initial={data} onRefresh={privacy.retry} />}
            </RemoteBody>
          </SettingsCard>

          <SettingsCard id={slug("consents")} icon="sparkles" title={t("consents.title")}>
            <RemoteBody remote={consents}>
              {(data) => <ConsentsSection initial={data} onRefresh={consents.retry} />}
            </RemoteBody>
          </SettingsCard>

          <SettingsCard id={slug("preferences")} icon="settings" title={t("preferences.title")}>
            <RemoteBody remote={preferences}>
              {(data) => <PreferencesSection initial={data} onRefresh={preferences.retry} />}
            </RemoteBody>
          </SettingsCard>

          <SettingsCard id={slug("steam")} icon="gamepad" title={t("steam.title")}>
            <RemoteBody remote={steam}>
              {(data) => <SteamSection initial={data} onRefresh={steam.retry} />}
            </RemoteBody>
          </SettingsCard>

          <SettingsCard id={slug("security")} icon="shield" title={t("security.title")}>
            <AccountSecuritySection
              linkAnchorId={slug("link-accounts")}
              onChanged={() => setSecurityVersion((value) => value + 1)}
            />
          </SettingsCard>

          <SettingsCard id={slug("age")} icon="calendar" title={t("age.title")}>
            <AccountAgeSection />
          </SettingsCard>

          <SettingsCard id={slug("deletion")} icon="trash" tone="danger" title={t("deletion.title")}>
            <AccountDeletionSection key={securityVersion} />
          </SettingsCard>
        </div>
      </div>
    </div>
  );
}

/** Başlıktaki hesap özeti: dört ayarın güncel durumu. Veri henüz yoksa "…" gösterilir; hata özeti bozmaz. */
function SettingsSummary({
  privacy,
  preferences,
  consents,
  steam
}: {
  privacy: Remote<PrivacySettings>;
  preferences: Remote<Preferences>;
  consents: Remote<Consents>;
  steam: Remote<LinkedSteam>;
}) {
  const t = useTranslations("AccountSettings");
  const locale = useLocale();
  const href = (key: SectionKey) => `#${sectionSlug(key, locale)}`;
  const pending = t("summary.pending");
  const ready = <T,>(remote: Remote<T>): T | null => (remote.state.status === "ready" ? remote.state.data : null);
  const p = ready(privacy);
  const pref = ready(preferences);
  const c = ready(consents);
  const s = ready(steam);

  return (
    <div className="grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
      <StatusChip
        href={href("privacy")}
        icon="eye"
        label={t("summary.visitors")}
        value={p ? t(`summary.guest.${p.guestProfileAccess}`) : pending}
      />
      <StatusChip
        href={href("preferences")}
        icon={pref?.theme === "LIGHT" ? "sun" : "moon"}
        label={t("summary.appearance")}
        value={pref ? `${t(`summary.locale.${pref.locale}`)} · ${t(`preferences.theme.options.${pref.theme}`)}` : pending}
      />
      <StatusChip
        href={href("consents")}
        icon="sparkles"
        label={t("summary.recommendations")}
        value={c ? (c.recommendation ? t("summary.on") : t("summary.off")) : pending}
        tone={c?.recommendation ? "good" : "neutral"}
      />
      <StatusChip
        href={href("steam")}
        icon="gamepad"
        label={t("steam.title")}
        value={s ? (s.linked ? t("summary.steamLinked") : t("summary.steamNotLinked")) : pending}
        tone={s?.linked ? "good" : "neutral"}
      />
    </div>
  );
}
