import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ContentEditorScreen } from "@/features/content";

/** Haber paylaşma ekranı arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("newNews.title"), description: t("newNews.description"), robots: { index: false, follow: false } };
}

/** "Haber Paylaş": açılışta kullanıcının en son kaydettiği kendi taslağı yüklenir (otomatik kayıt yok). */
export default function ShareNewsPage() {
  return (
    <Suspense>
      <ContentEditorScreen mode="news" />
    </Suspense>
  );
}
