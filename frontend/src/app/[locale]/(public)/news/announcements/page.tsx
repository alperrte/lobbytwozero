import { Suspense } from "react";
import { AnnouncementsScreen } from "@/features/content";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("newsAnnouncements");

/** Resmî LTZ duyuruları (herkese açık). */
export default function AnnouncementsPage() {
  return (
    <Suspense>
      <AnnouncementsScreen />
    </Suspense>
  );
}
