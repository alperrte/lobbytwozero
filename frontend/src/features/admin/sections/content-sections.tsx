"use client";

import { AdminAnnouncementComposer } from "@/features/content";
import type { AdminSection } from "./types";

function AnnouncementSection() {
  return <AdminAnnouncementComposer />;
}

/**
 * Content bölümleri. "Resmî duyuru", content-service'in mevcut içerik uçlarıyla (`type=ANNOUNCEMENT`) duyuru oluşturur ve
 * yayımlar; duyuru Topluluk → Haberler akışında rozetle görünür. Yetki content-service'tedir (yalnız ADMIN).
 */
export const contentSections: AdminSection[] = [
  { id: "content.announcement", group: "content", label: "Resmî duyuru", icon: "newspaper", Component: AnnouncementSection }
];
