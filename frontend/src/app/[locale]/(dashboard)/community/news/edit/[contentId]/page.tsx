import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { ContentEditorScreen, isContentId } from "@/features/content";

/** Düzenleme ekranı arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("edit.title"), description: t("edit.description"), robots: { index: false, follow: false } };
}

/**
 * Haber ya da duyuru düzenleme sayfası. Kimlik biçimi geçersizse 404; içeriği okuma ve düzenleme yetkisi denetimi istemci
 * ekranındadır (sahip değilse "düzenleyemezsin" ekranı çıkar, karar content-service'tedir).
 */
export default async function EditNewsPage({ params }: { params: Promise<{ contentId: string }> }) {
  const { contentId } = await params;
  if (!isContentId(contentId)) notFound();
  return (
    <Suspense>
      <ContentEditorScreen mode="edit" contentId={contentId} />
    </Suspense>
  );
}
