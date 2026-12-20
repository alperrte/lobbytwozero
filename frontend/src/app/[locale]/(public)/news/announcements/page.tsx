import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

/**
 * Eski "Resmî duyurular" adresi: ayrı duyuru bölümü yoktur; resmî duyurular haber akışında rozetle ayrılır (2026-12-19).
 * Etkinliğe bağlı duyuru bağlantısı (`?event=`) süzgeç olarak korunur.
 */
export default async function LegacyAnnouncementsPage({ searchParams }: { searchParams: SearchParams }) {
  const event = (await searchParams).event;
  const query = typeof event === "string" && event ? { event } : undefined;
  return redirect({ href: query ? { pathname: "/community/news", query } : "/community/news", locale: await getLocale() });
}
