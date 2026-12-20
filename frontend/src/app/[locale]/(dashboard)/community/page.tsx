import { getTranslations } from "next-intl/server";
import { FeedScreen } from "@/features/community";

/** Sayfa metaverisi (`Community.meta`); oturumlu alan olduğu için arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("feed.title"), description: t("feed.description"), robots: { index: false, follow: false } };
}

/** `/community`: Topluluk akışı (genel gönderiler ve görünür forumların konuları). */
export default function CommunityPage() {
  return <FeedScreen />;
}
