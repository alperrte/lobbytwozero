import { getTranslations } from "next-intl/server";
import { ForumsScreen } from "@/features/community";

/** Sayfa metaverisi (`Community.meta`); oturumlu alan olduğu için arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("forums.title"), description: t("forums.description"), robots: { index: false, follow: false } };
}

/** `/community/forums`: oyun forumları dizini. */
export default function ForumsPage() {
  return <ForumsScreen />;
}
