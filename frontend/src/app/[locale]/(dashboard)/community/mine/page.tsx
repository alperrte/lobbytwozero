import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/**
 * "Gönderilerim" artık profil sekmesidir (Profil → Gönderilerim). Eski bağlantılar kırılmasın diye bu adres süzgeçleriyle
 * birlikte profil sekmesine yönlenir.
 */
export default async function MyPostsRedirect({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const query = await searchParams;
  return redirect({ href: { pathname: "/profile", query: { ...plain(query), tab: "posts" } }, locale: await getLocale() });
}

function plain(query: Record<string, string | string[] | undefined>): Record<string, string> {
  const result: Record<string, string> = {};
  for (const [key, value] of Object.entries(query)) {
    if (typeof value === "string" && key !== "tab" && key !== "view") result[key] = value;
  }
  return result;
}
