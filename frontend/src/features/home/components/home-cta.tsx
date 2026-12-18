import { getTranslations } from "next-intl/server";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Link } from "@/shared/lib/i18n/navigation";

/** Sayfa sonundaki kayıt çağrısı (yalnız misafirde gösterilir; sarmalayıcı `GuestOnly`). */
export async function HomeCta() {
  const t = await getTranslations("Home.cta");
  return (
    <section aria-labelledby="home-cta-title" className="home-reveal rounded-panel border border-border bg-surface-elevated p-8 text-center sm:p-12">
      <h2 id="home-cta-title" className="font-display text-3xl font-bold tracking-tight text-text-primary sm:text-4xl">
        {t("title")}
      </h2>
      <p className="mx-auto mt-3 max-w-prose text-text-secondary">{t("lead")}</p>
      <Link href="/register" className={buttonClass("primary", "md", "mt-6 h-12 px-6 text-base")}>
        {t("action")}
      </Link>
    </section>
  );
}
