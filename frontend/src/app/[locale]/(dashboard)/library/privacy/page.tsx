import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

/** Kütüphane görünürlüğü User Service'in gizlilik ayarlarında yönetilir; eski bağlantı kütüphaneye yönlenir. */
export default async function Page() {
  redirect({ href: "/library", locale: await getLocale() });
}
