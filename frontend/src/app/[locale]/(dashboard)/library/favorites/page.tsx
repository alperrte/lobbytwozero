import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Favoriler artık "Tüm oyunlar" listesindeki süzgeçtir; eski bağlantılar süzgeçli listeye yönlenir. */
export default async function Page() {
  redirect({ href: { pathname: "/library", query: { favorite: "true" } }, locale: await getLocale() });
}
