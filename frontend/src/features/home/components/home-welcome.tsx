import { getTranslations } from "next-intl/server";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";

const shortcuts = [
  { key: "library", href: "/library", icon: "library" },
  { key: "games", href: "/games", icon: "gamepad" },
  { key: "news", href: "/news", icon: "newspaper" },
  { key: "community", href: "/community", icon: "users" }
] as const satisfies ReadonlyArray<{ key: string; href: string; icon: IconName }>;

/** Girişli kullanıcıda hero yerine gelen kişisel şerit: sık kullanılan yerlere kısayollar. Kişisel veri göstermez. */
export async function HomeWelcome() {
  const t = await getTranslations("Home.welcome");
  return (
    <section aria-labelledby="home-welcome-title" className="rounded-panel border border-border bg-surface p-6 sm:p-8">
      <h1 id="home-welcome-title" className="font-display text-3xl font-bold tracking-tight text-text-primary sm:text-4xl">
        {t("title")}
      </h1>
      <p className="mt-2 text-text-secondary">{t("lead")}</p>
      <ul className="mt-6 grid grid-cols-2 gap-3 lg:grid-cols-4">
        {shortcuts.map((item) => (
          <li key={item.key}>
            <Link
              href={item.href}
              className="flex min-h-14 items-center gap-3 rounded-control border border-border bg-surface-elevated px-4 font-semibold text-text-primary transition-colors hover:border-primary/60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Icon name={item.icon} className="size-5 shrink-0 text-brand-text" />
              {t(item.key)}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
