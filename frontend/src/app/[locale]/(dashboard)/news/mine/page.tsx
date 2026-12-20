import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Eski "İçeriklerim" adresi: kendi yayımlanmış haberleri profilin "Haberler" sekmesindedir (2026-12-19). */
export default async function LegacyMyContentsPage() {
  return redirect({ href: { pathname: "/profile", query: { tab: "news" } }, locale: await getLocale() });
}
