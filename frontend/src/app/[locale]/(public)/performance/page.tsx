import { redirect } from "@/shared/lib/i18n/navigation";
import { getLocale } from "next-intl/server";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("performance");

/** Performans sayfası doğrudan panelin kendisidir; ayrı bir tanıtım sayfası yoktur. */
export default async function PerformancePage() {
  redirect({ href: "/performance/dashboard", locale: await getLocale() });
}
