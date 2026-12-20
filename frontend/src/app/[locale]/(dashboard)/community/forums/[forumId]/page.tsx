import { getTranslations } from "next-intl/server";
import { ForumTopicsScreen } from "@/features/community";

/** Sayfa metaverisi (`Community.meta`); oturumlu alan olduğu için arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("forum.title"), description: t("forum.description"), robots: { index: false, follow: false } };
}

/** `/community/forums/[forumId]`: bir forumun konuları. Kimliğin geçerliliği ekranda doğrulanır. */
export default async function ForumPage({ params }: { params: Promise<{ forumId: string }> }) {
  const { forumId } = await params;
  return <ForumTopicsScreen forumId={forumId} />;
}
