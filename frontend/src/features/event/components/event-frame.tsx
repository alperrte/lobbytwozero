"use client";

import type { ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link, usePathname } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useViewer } from "../hooks/use-viewer";

type TabId = "events" | "calendar" | "mine";
const TABS: ReadonlyArray<{ id: TabId; href: "/events" | "/events/calendar" | "/events/mine"; icon: IconName }> = [
  { id: "events", href: "/events", icon: "calendar" },
  { id: "calendar", href: "/events/calendar", icon: "clock" },
  { id: "mine", href: "/events/mine", icon: "userCheck" }
];

/** Alt sayfalarda yanlış sekmeyi seçmemek için liste yolunu tam eşleşmeyle denetler. */
function activeTab(pathname: string): TabId | null {
  if (pathname.startsWith("/events/calendar")) return "calendar";
  if (pathname.startsWith("/events/mine")) return "mine";
  if (pathname === "/events") return "events";
  return null;
}

/** Etkinlikler bölümünün sayfa içi gezinmesi. Ortak kabuğun sidebar'ının yerine geçmez. */
export function EventTabs() {
  const t = useTranslations("Event.nav");
  const pathname = usePathname();
  const current = activeTab(pathname);
  return (
    <nav aria-label={t("label")} className="mb-5 border-b border-border">
      <ul className="-mb-px flex gap-1 overflow-x-auto">
        {TABS.map((tab) => (
          <li key={tab.id} className="shrink-0">
            <Link
              href={tab.href}
              aria-current={current === tab.id ? "page" : undefined}
              className={cn(
                "inline-flex min-h-11 items-center gap-2 border-b-2 px-3 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus sm:px-4",
                current === tab.id ? "border-primary text-text-primary" : "border-transparent text-text-secondary hover:text-text-primary"
              )}
            >
              <Icon name={tab.icon} className={cn("size-4", current === tab.id && "text-brand-text")} />
              {t(tab.id)}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}

/** Sayfa başlığı: kırmızı çizgi + h1 (Content ile aynı dil), sağda isteğe bağlı eylem. */
export function EventHeading({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return (
    <header className="mb-5 flex flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        <span aria-hidden="true" className="mb-3 block h-1 w-10 bg-primary" />
        <h1 className="font-display text-2xl font-bold text-text-primary sm:text-3xl">{title}</h1>
        {description ? <p className="mt-1.5 max-w-2xl text-sm leading-6 text-text-secondary">{description}</p> : null}
      </div>
      {action}
    </header>
  );
}

/** Oluştur düğmesi: yalnız rol ipucu olan oturumda (KD-1: PLAYER/MODERATOR/ADMIN). Karar sunucudadır. */
export function CreateEventButton() {
  const t = useTranslations("Event.actions");
  const viewer = useViewer();
  if (!viewer.canCreate) return null;
  return (
    <Link href="/events/new" className={buttonClass("primary")}>
      <Icon name="plus" className="size-4" />
      {t("create")}
    </Link>
  );
}
