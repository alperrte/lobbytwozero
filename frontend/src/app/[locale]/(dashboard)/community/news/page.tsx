import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { CommunityFrame } from "@/features/community";
import { NewsFeedScreen, ShareNewsLink } from "@/features/content";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

/**
 * Haber akışı herkese açıktır ve sitemap'tedir (`pages.ts` → `news`). Topluluk (dashboard) grubu varsayılan olarak
 * `noindex` yayınladığından bu sayfa açıkça indekslenebilir işaretlenir.
 */
export async function generateMetadata() {
  return { ...(await buildPageMetadata("news")), robots: { index: true, follow: true } };
}

/**
 * Topluluk → Haberler sekmesi: Topluluk'un ortak başlık/sekme çerçevesi içinde content-service haber akışı. Veri ve yetki
 * content-service'tedir (Topluluk backend'i kullanılmaz). Süzgeçler adreste; istemci bileşenleri `useSearchParams` kullandığı
 * için Suspense içinde.
 */
export default async function CommunityNewsPage() {
  const t = await getTranslations("Content.feed");
  return (
    <Suspense>
      <CommunityFrame title={t("title")} headingHidden action={<ShareNewsLink />}>
        <NewsFeedScreen />
      </CommunityFrame>
    </Suspense>
  );
}
