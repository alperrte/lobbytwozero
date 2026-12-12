"use client";

import type { ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link, usePathname } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useViewer } from "../hooks/use-viewer";

type TabId = "news" | "announcements" | "mine" | "drafts";
type TabHref = "/news" | "/news/announcements" | "/news/mine" | "/news/drafts";
const TABS: ReadonlyArray<{ id: TabId; href: TabHref; icon: "newspaper" | "shield" | "fileText" | "pencil"; private?: boolean }> = [
  { id: "news", href: "/news", icon: "newspaper" },
  { id: "announcements", href: "/news/announcements", icon: "shield" },
  { id: "mine", href: "/news/mine", icon: "fileText", private: true },
  { id: "drafts", href: "/news/drafts", icon: "pencil", private: true }
];

function activeTab(pathname: string): TabId | null {
  if (pathname.startsWith("/news/announcements")) return "announcements";
  if (pathname.startsWith("/news/mine")) return "mine";
  if (pathname.startsWith("/news/drafts")) return "drafts";
  if (pathname === "/news") return "news";
  return null;
}

/**
 * Haberler bölümünün sayfa içi gezinmesi (referans tasarımdaki sol menünün karşılığı). Ortak kabuğun sidebar'ının yerine geçmez;
 * yalnız bu bölümün ekranları arasında gezinir. "İçeriklerim" ve "Taslaklarım" yalnız oturum açmış kullanıcıya gösterilir.
 */
export function ContentTabs() {
  const t = useTranslations("Content.nav");
  const pathname = usePathname();
  const viewer = useViewer();
  const current = activeTab(pathname);
  const tabs = TABS.filter((tab) => !tab.private || viewer.status === "authenticated");
  return (
    <nav aria-label={t("label")} className="mb-6 border-b border-border">
      <ul className="-mb-px flex gap-1 overflow-x-auto">
        {tabs.map((tab) => (
          <li key={tab.id} className="shrink-0">
            <Link
              href={tab.href}
              aria-current={current === tab.id ? "page" : undefined}
              className={cn(
                "inline-flex min-h-11 items-center gap-2 border-b-2 px-3 text-sm sm:px-4 font-semibold transition-colors focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus",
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

/** Oluşturma eylemleri: herkes haber yazabilir; resmî duyuru düğmesi yalnız yöneticiye görünür (karar sunucudadır). */
export function CreateActions({ compact = false }: { compact?: boolean }) {
  const t = useTranslations("Content.actions");
  const viewer = useViewer();
  return (
    <div className="flex flex-wrap items-center gap-2">
      {viewer.isAdmin ? (
        <Link href="/news/announcements/new" className={buttonClass("secondary", compact ? "sm" : "md")}>
          <Icon name="shield" className="size-4" />
          {t("newAnnouncement")}
        </Link>
      ) : null}
      <Link href="/news/new" className={buttonClass("primary", compact ? "sm" : "md")}>
        <Icon name="pencil" className="size-4" />
        {t("create")}
      </Link>
    </div>
  );
}

/** Kısa sayfa başlığı (liste ve yönetim ekranları): kırmızı çizgi + başlık + açıklama, sağda eylemler. */
export function ContentHeading({ title, description, actions }: { title: string; description: string; actions?: ReactNode }) {
  return (
    <header className="mb-5 flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-2xl">
        <div aria-hidden="true" className="mb-3 h-1 w-10 bg-primary" />
        <h1 className="font-display text-3xl font-bold tracking-tight text-text-primary text-balance sm:text-4xl">{title}</h1>
        <p className="mt-2 text-sm leading-6 text-text-secondary">{description}</p>
      </div>
      {actions}
    </header>
  );
}

/** Dekoratif açılı çizgiler (yalnız SVG + marka tokenı; fotoğraf yok). */
function HeroLines() {
  const paths = [
    "M140 0 L60 120 L-40 120",
    "M260 0 L180 120 L60 120",
    "M420 0 L300 180 L120 180",
    "M520 30 L420 180 L360 180",
    "M600 90 L540 180"
  ];
  return (
    <svg aria-hidden="true" focusable="false" viewBox="0 0 600 180" preserveAspectRatio="xMaxYMid slice" className="ltz-hero-lines pointer-events-none absolute inset-y-0 end-0 hidden h-full text-primary lg:block lg:w-[28%] xl:w-[34%]">
      {paths.map((d, index) => (
        <path key={d} d={d} fill="none" stroke="currentColor" strokeWidth={index === 2 ? 2.5 : 1.25} opacity={index === 2 ? 0.9 : 0.45} style={{ ["--i" as string]: index }} />
      ))}
    </svg>
  );
}

/**
 * Haberler ana sayfasının hero bandı (referans görseldeki başlık alanı): tek `h1`, kısa açıklama ve ana eylem. Görselin oyun
 * fotoğrafları lisanslı içerik olmadığı için kullanılmaz; yerine marka çizgileri vardır (sahte görsel yok).
 */
export function NewsHero() {
  const t = useTranslations("Content.hero");
  return (
    <section aria-labelledby="news-hero-title" className="ltz-news-hero ltz-cut ltz-cut-lg relative mb-6 overflow-hidden rounded-panel border border-border">
      <HeroLines />
      <div className="relative flex flex-col gap-6 px-5 py-8 sm:px-8 sm:py-10 lg:flex-row lg:items-end lg:justify-between">
        <div className="max-w-2xl">
          <h1 id="news-hero-title" className="font-display text-3xl font-bold uppercase leading-none tracking-tight text-text-primary sm:text-5xl">
            {t("title")}
          </h1>
          <p className="mt-4 max-w-xl text-base leading-relaxed text-text-secondary">{t("description")}</p>
        </div>
        <CreateActions />
      </div>
    </section>
  );
}
