import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ContentEditorScreen, isContentId } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("edit.title"), description: t("edit.description"), robots: { index: false, follow: false } };
}

export default async function EditContentPage({ params }: { params: Promise<{ contentId: string }> }) {
  const { contentId } = await params;
  if (!isContentId(contentId)) notFound();
  return (
    <Suspense>
      <ContentEditorScreen mode="edit" contentId={contentId} />
    </Suspense>
  );
}
