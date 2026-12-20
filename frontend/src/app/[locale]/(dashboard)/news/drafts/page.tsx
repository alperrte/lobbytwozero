import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/**
 * Eski "Taslaklarım" adresi: ayrı taslak listesi yoktur; en son kaydedilen taslak "Haber Paylaş" açılınca yüklenir
 * (2026-12-19). Taslak verisi silinmez.
 */
export default async function LegacyDraftsPage() {
  return redirect({ href: "/community/news/new", locale: await getLocale() });
}
