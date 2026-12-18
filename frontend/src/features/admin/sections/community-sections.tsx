"use client";

import { CommunityForumsPanel } from "../components/community-forums-panel";
import { CommunityReportsPanel } from "../components/community-reports-panel";
import type { AdminSection, SectionContext } from "./types";

function ReportsSection({ setBadge }: SectionContext) {
  return <CommunityReportsPanel onCount={setBadge} />;
}

function ForumsSection() {
  return <CommunityForumsPanel />;
}

/**
 * Community servisi bölümleri (Community'nin \`/api/v1/community/admin/**\` uçları). Yetki Community sunucusundadır:
 * MODERATOR veya ADMIN rolü gerekir; her moderasyon işlemi gerekçesiyle Community denetim kaydına yazılır.
 */
export const communitySections: AdminSection[] = [
  { id: "community.reports", group: "community", label: "Raporlar", icon: "shield", eager: true, Component: ReportsSection },
  { id: "community.forums", group: "community", label: "Forumlar", icon: "messages", Component: ForumsSection }
];
