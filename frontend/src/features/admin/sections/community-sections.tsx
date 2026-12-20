"use client";

import { CommunityForumsPanel } from "../components/community-forums-panel";
import { ConsoleModerationQueue } from "../components/console-moderation-queue";
import type { AdminSection } from "./types";

/** Rapor kuyruğu bölümü (Admin Service moderasyon kuyruğu). */
function ReportsSection() {
  return <ConsoleModerationQueue />;
}

/** Forum yönetimi bölümü (Community yönetim uçları). */
function ForumsSection() {
  return <CommunityForumsPanel />;
}

/**
 * Community bölümleri. "Raporlar", Admin Service'in moderasyon kuyruğudur (`/api/v1/admin/moderation/cases`): gönderi ve
 * yorum raporları için gizleme, geri açma ve raporu reddetme kararları orada verilir ve Community'ye olayla iletilir.
 * "Forumlar", Community'nin `/api/v1/community/admin/forums` uçlarıdır. Yetki her iki serviste de sunucudadır.
 * Bölüm etiketleri yönetim panelinin diğer bölümleri gibi sabit Türkçedir (panel i18n sağlayıcısı olmayan dahili araçtır).
 */
export const communitySections: AdminSection[] = [
  { id: "community.reports", group: "community", label: "Raporlar", icon: "shield", Component: ReportsSection },
  { id: "community.forums", group: "community", label: "Forumlar", icon: "messages", Component: ForumsSection }
];
