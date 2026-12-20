import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ContentEditorScreen } from "@/features/content";

/** Duyuru oluşturma ekranı arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Content.editor");
  return { title: t("titleAnnouncement"), robots: { index: false, follow: false } };
}

/**
 * Topluluk içindeki sade "Resmî duyuru oluştur" formu (`simpleAnnouncement`: özet, kaynak ve sınıflandırma yok). Yalnız yönetici
 * kullanabilir; rol denetimi ekranda yapılır ve yetki content-service'tedir. `useSearchParams` kullanan istemci bileşenleri için
 * Suspense içindedir.
 */
export default function CreateAnnouncementPage() {
  return (
    <Suspense>
      <ContentEditorScreen mode="announcement" simpleAnnouncement />
    </Suspense>
  );
}
