import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/** "Yeniden paylaşımlarım" artık Profil → Gönderilerim sekmesinin alt görünümüdür; eski adres oraya yönlenir. */
export default async function MyRepostsRedirect({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const sort = (await searchParams).sort;
  return redirect({
    href: { pathname: "/profile", query: { tab: "posts", view: "reposts", ...(typeof sort === "string" ? { sort } : {}) } },
    locale: await getLocale()
  });
}
