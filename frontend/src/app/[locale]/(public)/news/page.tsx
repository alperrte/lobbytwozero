import { Suspense } from "react";
import { NewsHomeScreen } from "@/features/content";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("news");

/** Haberler ve duyurular (herkese açık). Filtreler URL'dedir; istemci bileşeni `useSearchParams` kullandığı için Suspense içinde. */
export default function NewsPage() {
  return (
    <Suspense>
      <NewsHomeScreen />
    </Suspense>
  );
}
