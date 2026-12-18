import { getTranslations } from "next-intl/server";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Link } from "@/shared/lib/i18n/navigation";
import { HeroArt } from "./hero-art";

const ctaSize = "h-12 px-6 text-base";

/** Misafir ziyaretçinin ilk gördüğü alan. Tek birincil eylem: kayıt. Oyunlara göz atmak ve giriş ikincildir. */
export async function HomeHero() {
  const t = await getTranslations("Home.hero");
  return (
    <section aria-labelledby="home-hero-title" className="relative overflow-hidden rounded-panel border border-border bg-surface">
      <div className="grid items-center gap-8 p-6 sm:p-10 xl:grid-cols-[1.1fr_0.9fr] xl:gap-12 xl:p-14">
        <div>
          <p className="text-sm font-semibold uppercase tracking-wider text-brand-text">{t("eyebrow")}</p>
          <h1 id="home-hero-title" className="mt-3 font-display text-4xl font-bold leading-tight tracking-tight text-balance text-text-primary sm:text-5xl xl:text-6xl">
            {t("title")}
          </h1>
          <p className="mt-5 max-w-prose text-lg text-text-secondary">{t("lead")}</p>
          <div className="mt-8 flex flex-wrap items-center gap-3">
            <Link href="/register" className={buttonClass("primary", "md", ctaSize)}>
              {t("primary")}
            </Link>
            <Link href="/games" className={buttonClass("secondary", "md", ctaSize)}>
              {t("secondary")}
            </Link>
          </div>
          <p className="mt-5 text-sm text-text-secondary">
            {t("haveAccount")}{" "}
            <Link href="/login" className="font-semibold text-brand-text hover:underline">
              {t("login")}
            </Link>
          </p>
        </div>
        <div className="flex justify-center xl:justify-end">
          <HeroArt />
        </div>
      </div>
    </section>
  );
}
