import { getLocale } from "next-intl/server";
import { notFound } from "next/navigation";
import { isContentId } from "@/features/content";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Eski düzenleme adresi → Topluluk → Haberler düzenleme adresi. */
export default async function LegacyEditNewsPage({ params }: { params: Promise<{ contentId: string }> }) {
  const { contentId } = await params;
  if (!isContentId(contentId)) notFound();
  return redirect({ href: { pathname: "/community/news/edit/[contentId]", params: { contentId } }, locale: await getLocale() });
}
