import { panelSurfaceClass } from "@/shared/components/ui/styles";
import { getTranslations } from "next-intl/server";
import { Icon, type IconName } from "@/shared/components/ui/icons";

const items = [
  { key: "library", icon: "library" },
  { key: "hardware", icon: "cpu" },
  { key: "recommendation", icon: "sparkles" },
  { key: "social", icon: "users" }
] as const satisfies ReadonlyArray<{ key: string; icon: IconName }>;

/** Yalnız çalışan yeteneklerin kısa anlatımı. Olmayan ölçüm ya da özellik iddia edilmez; masaüstü uygulaması "yakında" der. */
export async function HomeFeatures() {
  const t = await getTranslations("Home.features");
  return (
    <section aria-labelledby="home-features-title" className="home-reveal">
      <h2 id="home-features-title" className="font-display text-2xl font-semibold text-text-primary sm:text-3xl">
        {t("title")}
      </h2>
      <p className="mt-2 max-w-prose text-text-secondary">{t("lead")}</p>
      <ul className="mt-6 grid gap-4 sm:grid-cols-2 2xl:grid-cols-4">
        {items.map((item) => (
          <li key={item.key} className={`${panelSurfaceClass} p-5 transition-colors hover:border-control-border`}>
            <span className="inline-flex size-11 items-center justify-center rounded-control bg-surface-elevated text-brand-text">
              <Icon name={item.icon} className="size-6" />
            </span>
            <h3 className="mt-4 font-display text-lg font-semibold text-text-primary">{t(`${item.key}.title`)}</h3>
            <p className="mt-2 text-sm text-text-secondary">{t(`${item.key}.body`)}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}
