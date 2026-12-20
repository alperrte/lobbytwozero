"use client";

import { useId, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { MyPostsPanel } from "@/features/community";
import { ProfileNewsPanel } from "@/features/content";
import { MyHardwareReviews } from "@/features/hardware/components/my-hardware-reviews";
import { useMyProfile } from "../hooks/use-my-profile";
import { useRemote, type Remote } from "../hooks/use-remote";
import { getFriends, getHardwareSummary, getLibraryStats } from "../services/activity-api";
import { getOnboarding, type OnboardingState } from "../services/onboarding-api";
import type { FriendsPage, HardwareSummary, LibraryStats } from "../types/activity.types";
import type { MyProfile, ProfileStats, SteamLink } from "../types/profile.types";
import { ProfileActivity } from "./profile-activity";
import { ProfileFriends } from "./profile-friends";
import { ProfileGames } from "./profile-games";
import { ProfileHardware } from "./profile-hardware";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { primaryLinkClass, ProfileHeader } from "./profile-header";
import { ProfileOverview } from "./profile-overview";
import { ProfilePerformance } from "./profile-performance";
import { ProfileStateNotice } from "./profile-state-notice";
import { ProfileStatsStrip } from "./profile-stats";
import { panelId, ProfileTabs, profileTabs, tabId, type ProfileTabId } from "./profile-tabs";

/**
 * Kendi profilin: başlık, istatistik şeridi ve sekmeler. Profil `GET /user/me`'den gelir. Arkadaş, oyun ve bilgisayar sayıları
 * ile sekme içerikleri Social, Library, Community, Hardware ve Performance servislerinden okunur; her bölüm kendi hatasını
 * gösterir ve diğerlerini bozmaz. Yalnız rütbe, rozet, imza ve durum mesajı henüz önizlemedir.
 */
export function ProfileView() {
  const session = useRequireSession();
  const accountId = session.status === "authenticated" ? session.me.accountId : null;
  const { state, retry } = useMyProfile(session.status === "authenticated", { steam: true, statsFor: accountId });
  const t = useTranslations("Profile");

  if (session.status !== "authenticated" || state.status === "loading") {
    return (
      <ProfileSkeleton label={t("loading")} />
    );
  }
  if (state.status === "error") {
    return (
      <ProfileStateNotice
        title={t("errorTitle")}
        body={t("errorBody")}
        actionLabel={t("retry")}
        onAction={retry}
      />
    );
  }

  return (
    <ProfileContent accountId={accountId} profile={state.profile} steam={state.steam} stats={state.stats} />
  );
}

/**
 * Yüklenmiş kendi profilin: başlık, sekme çubuğu ve seçili sekmenin içeriği. Adreste `tab=posts` varsa "Gönderilerim"
 * sekmesiyle açılır.
 */
function ProfileContent({
  accountId,
  profile,
  steam,
  stats
}: {
  accountId: string | null;
  profile: MyProfile;
  steam: SteamLink | null;
  stats: ProfileStats | null;
}) {
  const t = useTranslations("Profile");
  const prefix = useId();
  const params = useSearchParams();
  const router = useRouter();
  // Adresten yalnız "Gönderilerim" (eski /community/mine bağlantıları, "Tümünü gör") ve "Haberler" (eski /news/mine) açılır.
  const tabParam = params.get("tab");
  const requested: ProfileTabId | null = tabParam === "posts" || tabParam === "news" ? tabParam : null;
  const [active, setActive] = useState<ProfileTabId>(requested ?? "overview");
  const [seen, setSeen] = useState(requested);
  if (requested !== seen) {
    setSeen(requested);
    if (requested) setActive(requested);
  }

  function select(tab: ProfileTabId) {
    setActive(tab);
    if (tab === "posts" || tab === "news") {
      if (requested !== tab) router.replace({ pathname: "/profile", query: { tab } }, { scroll: false });
    } else if (params.size > 0) {
      // Gönderilerim'in sekme/süzgeç sorgusu başka sekmede adreste kalmaz.
      router.replace("/profile", { scroll: false });
    }
  }
  const library = useRemote("library", getLibraryStats);
  const friends = useRemote("friends", getFriends);
  const hardware = useRemote("hardware", getHardwareSummary);
  const onboarding = useRemote("onboarding", getOnboarding);

  return (
    <div className="ltz-rounded flex flex-col gap-6">
      <ProfileHeader
        profile={profile}
        action={
          <Link href="/profile/edit" className={primaryLinkClass}>
            {t("editProfile")}
          </Link>
        }
      />
      <ProfileStatsStrip friends={friends} library={library} hardware={hardware} stats={stats} />
      <div className="flex flex-col gap-6">
        <ProfileTabs active={active} onChange={select} idPrefix={prefix} />
        {profileTabs.map((tab) => (
          <div
            key={tab}
            role="tabpanel"
            id={panelId(prefix, tab)}
            aria-labelledby={tabId(prefix, tab)}
            hidden={tab !== active}
          >
            {tab === active ? (
              <TabBody
                tab={tab}
                accountId={accountId}
                profile={profile}
                steam={steam}
                library={library}
                friends={friends}
                hardware={hardware}
                onboarding={onboarding}
              />
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}

/** Seçili sekmenin içeriğini çizer. */
function TabBody({
  tab,
  accountId,
  profile,
  steam,
  library,
  friends,
  hardware,
  onboarding
}: {
  tab: ProfileTabId;
  accountId: string | null;
  profile: MyProfile;
  steam: SteamLink | null;
  library: Remote<LibraryStats>;
  friends: Remote<FriendsPage>;
  hardware: Remote<HardwareSummary>;
  onboarding: Remote<OnboardingState>;
}) {
  switch (tab) {
    case "overview":
      return <ProfileOverview profile={profile} steam={steam} onboarding={onboarding} />;
    case "activity":
      return accountId ? <ProfileActivity userId={accountId} /> : null;
    case "posts":
      return <MyPostsPanel />;
    case "news":
      return <ProfileNewsPanel />;
    case "games":
      return <ProfileGames library={library} />;
    case "friends":
      return <ProfileFriends friends={friends} />;
    case "hardware":
      return <ProfileHardware hardware={hardware} />;
    case "hardwareReviews":
      return accountId ? <MyHardwareReviews /> : null;
    case "performanceReviews":
      return accountId ? <ProfilePerformance accountId={accountId} /> : null;
  }
}

/** Profil yüklenirken gösterilen iskelet; `label` ekran okuyucuya duyurulur. */
function ProfileSkeleton({ label }: { label: string }) {
  return (
    <div role="status" aria-live="polite" className="flex flex-col gap-6">
      <span className="sr-only">{label}</span>
      <div className="motion-safe:animate-pulse rounded-float border border-border bg-surface">
        <div className="h-40 rounded-t-float bg-surface-elevated sm:h-56" />
        <div className="flex flex-col gap-3 px-5 py-6 sm:px-6">
          <div className="h-6 w-48 rounded-control bg-surface-elevated" />
          <div className="h-4 w-32 rounded-control bg-surface-elevated" />
          <div className="h-4 w-full max-w-prose rounded-control bg-surface-elevated" />
        </div>
      </div>
    </div>
  );
}
