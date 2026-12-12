import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { MyContentsScreen } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("drafts.title"), description: t("drafts.description"), robots: { index: false, follow: false } };
}

export default function MyDraftsPage() {
  return (
    <Suspense>
      <MyContentsScreen view="drafts" />
    </Suspense>
  );
}
