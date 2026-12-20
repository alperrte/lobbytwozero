import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ContentEditorScreen } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.editor");
  return { title: t("titleAnnouncement"), robots: { index: false, follow: false } };
}

export default function CreateAnnouncementPage() {
  return (
    <Suspense>
      <ContentEditorScreen mode="announcement" simpleAnnouncement />
    </Suspense>
  );
}
