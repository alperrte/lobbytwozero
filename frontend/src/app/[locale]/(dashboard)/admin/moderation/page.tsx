import { getTranslations } from "next-intl/server";
import { ModerationScreen } from "@/features/admin/components/moderation-screen";

export async function generateMetadata() {
  const t = await getTranslations("AdminModeration");
  return { title: t("title"), robots: { index: false, follow: false } };
}

export default function ModerationPage() {
  return <ModerationScreen />;
}
