import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/**
 * Eski "Resmî duyuru oluştur" adresi: yeni Content duyuru formuna yönlendirilir.
 */
export default async function LegacyNewAnnouncementPage() {
  return redirect({ href: "/community/news/announcements/new", locale: await getLocale() });
}
