import { getLocale } from "next-intl/server";
import { notFound } from "next/navigation";
import { isContentId } from "@/features/content";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Eski haber adresi: haberler Topluluk'a taşındı (2026-12-19); paylaşılmış bağlantılar yeni adrese yönlenir. */
export default async function LegacyNewsDetailPage({ params }: { params: Promise<{ contentId: string }> }) {
  const { contentId } = await params;
  if (!isContentId(contentId)) notFound();
  return redirect({ href: { pathname: "/community/news/[contentId]", params: { contentId } }, locale: await getLocale() });
}
