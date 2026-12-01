import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

export default async function ForYouHardwarePage() {
  return redirect({ href: "/for-you", locale: await getLocale() });
}
