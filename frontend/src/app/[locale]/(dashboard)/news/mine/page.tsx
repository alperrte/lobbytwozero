import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { MyContentsScreen } from "@/features/content";

export async function generateMetadata() {
  const t = await getTranslations("Content.meta");
  return { title: t("mine.title"), description: t("mine.description"), robots: { index: false, follow: false } };
}

export default function MyContentsPage() {
  return (
    <Suspense>
      <MyContentsScreen view="mine" />
    </Suspense>
  );
}
