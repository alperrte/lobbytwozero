import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ContentEditorScreen } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("newNews.title"), description: t("newNews.description"), robots: { index: false, follow: false } };
}

export default function NewNewsPage() {
  return (
    <Suspense>
      <ContentEditorScreen mode="news" />
    </Suspense>
  );
}
