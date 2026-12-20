import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Eski "Haber yaz" adresi → Topluluk → Haberler → "Haber Paylaş". */
export default async function LegacyNewNewsPage() {
  return redirect({ href: "/community/news/new", locale: await getLocale() });
}
