import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { PostDetailScreen } from "@/features/community";

/** Sayfa metaverisi (`Community.meta`); oturumlu alan olduğu için arama motorlarına kapalıdır (`noindex`). */
export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("post.title"), description: t("post.description"), robots: { index: false, follow: false } };
}

/** `/community/posts/[postId]`: gönderi detayı ve yorumlar (`?comment=` ile bildirimden derin bağlantı, `?edit=1` ile düzenleme). */
export default async function PostPage({ params }: { params: Promise<{ postId: string }> }) {
  const { postId } = await params;
  return (
    <Suspense>
      <PostDetailScreen postId={postId} />
    </Suspense>
  );
}
