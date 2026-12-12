import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ContentEditorScreen } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("newAnnouncement.title"), description: t("newAnnouncement.description"), robots: { index: false, follow: false } };
}

export default function NewAnnouncementPage() {
  return (
    <Suspense>
      <ContentEditorScreen mode="announcement" />
    </Suspense>
  );
}
