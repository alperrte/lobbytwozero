"use client";

import { panelSurfaceClass } from "@/shared/components/ui/styles";
import { useTranslations } from "next-intl";
import { useLibrary } from "@/features/library/hooks/use-library";
import type { LibraryStatistics } from "@/features/library/types/library";
import { useUnreadTotal } from "@/features/messaging/hooks/use-unread-total";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { useShellNotifications } from "@/shared/hooks/use-shell-notifications";
import { useShellUser } from "@/shared/hooks/use-shell-user";
import { Link } from "@/shared/lib/i18n/navigation";

const links = [
  { key: "games", href: "/games", icon: "gamepad" },
  { key: "news", href: "/community/news", icon: "newspaper" },
  { key: "community", href: "/community", icon: "users" },
  { key: "findTeam", href: "/find-team", icon: "users" }
] as const satisfies ReadonlyArray<{ key: string; href: string; icon: IconName }>;

const tile =
  "flex min-h-24 flex-col justify-between gap-3 rounded-control border border-border bg-surface-elevated p-4 text-text-primary";
const tileLink = `${tile} transition-colors hover:border-primary/60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus`;

function Tile({ icon, label, value, hint }: { icon: IconName; label: string; value: string | null; hint: string }) {
  return (
    <>
      <span className="flex items-center gap-2 text-sm font-semibold text-text-secondary">
        <Icon name={icon} className="size-4 shrink-0 text-brand-text" />
        {label}
      </span>
      <span>
        {value === null ? (
          <span aria-hidden="true" className="block h-8 w-16 rounded-control bg-border motion-safe:animate-pulse" />
        ) : (
          <span className="block font-display text-3xl font-bold leading-none">{value}</span>
        )}
        <span className="mt-1 block text-sm text-text-secondary">{hint}</span>
      </span>
    </>
  );
}

/**
 * Girişli kullanıcıda hero yerine gelen kişisel şerit: selam, kütüphane sayısı, okunmamış mesaj ve bildirim sayısı.
 * Yalnız gerçek sayaçlar gösterilir; bir sayaç yüklenemezse kutu değer yerine yalnız açıklamasını taşır.
 */
export function HomeWelcome() {
  const t = useTranslations("Home.welcome");
  const user = useShellUser();
  const stats = useLibrary<LibraryStatistics>({ kind: "statistics" });
  const unreadMessages = useUnreadTotal(true);
  const unreadNotifications = useShellNotifications().items.filter((item) => !item.read).length;
  const named = user !== null && user.hideInitials !== true && user.displayName.trim() !== "";

  const library = stats.data;
  const libraryValue = library ? String(library.totalGames) : stats.error ? "–" : null;
  const libraryHint = library ? t("libraryHint", { favorites: library.favoriteGames, completed: library.completedGames }) : t("libraryLabel");

  return (
    <section aria-labelledby="home-welcome-title" className={`${panelSurfaceClass} p-6 sm:p-8`}>
      <h1 id="home-welcome-title" className="font-display text-3xl font-bold tracking-tight text-text-primary sm:text-4xl">
        {named ? t("greeting", { name: user.displayName }) : t("title")}
      </h1>
      <p className="mt-2 text-text-secondary">{t("lead")}</p>
      <div className="mt-6 grid gap-3 sm:grid-cols-3">
        <Link href="/library" className={tileLink}>
          <Tile icon="library" label={t("library")} value={libraryValue} hint={libraryHint} />
        </Link>
        <Link href="/messages" className={tileLink}>
          <Tile
            icon="messages"
            label={t("messages")}
            value={String(unreadMessages)}
            hint={unreadMessages > 0 ? t("unreadMessages", { count: unreadMessages }) : t("noMessages")}
          />
        </Link>
        <div className={tile}>
          <Tile
            icon="bell"
            label={t("notifications")}
            value={String(unreadNotifications)}
            hint={unreadNotifications > 0 ? t("unreadNotifications", { count: unreadNotifications }) : t("noNotifications")}
          />
        </div>
      </div>
      <ul className="mt-4 flex flex-wrap gap-2">
        {links.map((item) => (
          <li key={item.key}>
            <Link
              href={item.href}
              className="inline-flex min-h-10 items-center gap-2 rounded-control border border-border px-3 text-sm font-semibold text-text-primary transition-colors hover:border-primary/60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Icon name={item.icon} className="size-4 shrink-0 text-brand-text" />
              {t(item.key)}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
