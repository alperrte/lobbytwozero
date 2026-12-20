import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { PostFormScreen } from "@/features/community";

/** Sayfa metaverisi (`Community.meta`); oturumlu alan olduğu için arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("new.title"), description: t("new.description"), robots: { index: false, follow: false } };
}

/** `/community/new`: gönderi oluşturma ekranı (giriş gerekir; eski `?forum=` bağlantıları konu ekranına yönlenir). */
export default function NewPostPage() {
  return (
    <Suspense>
      <PostFormScreen />
    </Suspense>
  );
}
