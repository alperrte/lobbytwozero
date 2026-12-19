"use client";

import { useCallback, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import type { AppPathname } from "@/shared/lib/i18n/routing";
import { cn } from "@/shared/utils/cn";
import { LtzGuideDrawer } from "../assistant/ltz-guide-drawer";
import { ConsentGate } from "./consent-gate";

export const hubSections = ["overview", "games", "friends", "players", "events", "history"] as const;
export type HubSection = (typeof hubSections)[number];

const sectionMeta: Record<HubSection, { href: AppPathname; icon: IconName }> = {
  overview: { href: "/for-you", icon: "sparkles" },
  games: { href: "/for-you/games", icon: "gamepad" },
  friends: { href: "/for-you/friends", icon: "userPlus" },
  players: { href: "/for-you/players", icon: "users" },
  events: { href: "/for-you/events", icon: "calendar" },
  history: { href: "/for-you/history", icon: "clock" }
};

/**
 * "Sana Özel" bölümlerinin ortak çerçevesi (bileşen; layout değildir — sayfa kabı AppShell/PageContainer'dadır).
 * Görünür sayfa başlığı yoktur (sekmeler en üst öğedir); h1 ekran okuyucu için sr-only kalır. Bölümler arası sekmeler,
 * LTZ Rehber düğmesi ve rıza kapısı. İçerik yalnız rıza açıkken çizilir.
 */
export function RecommendationHubFrame({ section, children }: { section: HubSection; children: ReactNode }) {
  const t = useTranslations("Recommendation");
  useRequireSession();
  const [guideOpen, setGuideOpen] = useState(false);
  // Dar ekranda sekmeler yatay kayar; etkin sekme görünür alanın dışında kalırsa yalnız nav'ın kendi kaydırması ayarlanır
  // (scrollIntoView sayfayı da kaydırabilirdi). Rıza kapısı içeriği geç çizebildiği için effect değil ref callback'i;
  // section değişince callback yenilenir. Rehber düğmesi rıza doğrulanınca gelip nav'ı daralttığından genişlik
  // değişimi de izlenir; kullanıcının elle kaydırması boyut değiştirmediği için geri alınmaz.
  const revealCurrentTab = useCallback((nav: HTMLElement | null) => {
    if (!nav) return;
    const reveal = () => {
      const active = nav.querySelector<HTMLElement>(`[data-section="${section}"]`);
      if (!active) return;
      const offset = active.getBoundingClientRect().left - nav.getBoundingClientRect().left;
      if (offset < 0 || offset + active.offsetWidth > nav.clientWidth) nav.scrollLeft += offset;
    };
    reveal();
    if (typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(reveal);
    observer.observe(nav);
    return () => observer.disconnect();
  }, [section]);
  return <>
    <h1 className="sr-only">{t(`sections.${section}.title`)}</h1>
    {/* Sekmeler ve Rehber düğmesi her genişlikte tek satırdır. Dar kapta (viewport değil; kenar çubuğu açıkken masaüstü de
        dardır) düğme yalnız ikona iner ki sekmeler kırpılmasın; sığmayan sekmeler yatay kayar. */}
    <ConsentGate header={(granted) => <div className="@container mb-5 border-b border-border pb-2"><div className="flex items-center gap-2">
      <nav ref={revealCurrentTab} aria-label={t("nav.label")} className="-mx-1 min-w-0 flex-1 overflow-x-auto px-1 pb-1 [scrollbar-color:var(--ltz-border)_transparent] [scrollbar-width:thin]">
        <ul className="flex w-max gap-1">
          {hubSections.map((item) => {
            const current = item === section;
            return <li key={item}>
              <Link href={sectionMeta[item].href} data-section={item} aria-current={current ? "page" : undefined} className={cn(
                "relative inline-flex h-10 items-center gap-2 rounded-control px-3 text-sm font-semibold whitespace-nowrap transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus motion-reduce:transition-none",
                current ? "bg-surface-elevated text-text-primary after:absolute after:inset-x-3 after:-bottom-1 after:h-0.5 after:bg-primary" : "text-text-secondary hover:bg-surface-elevated hover:text-text-primary"
              )}>
                <Icon name={sectionMeta[item].icon} className="size-4 shrink-0" />
                {t(`nav.${item}`)}
              </Link>
            </li>;
          })}
        </ul>
      </nav>
      {granted ? <button type="button" className={ovalButtonClass({ variant: "secondary", size: "compact", className: "mb-1 shrink-0 @max-5xl:px-3" })} aria-haspopup="dialog" title={t("guide.open")} onClick={() => setGuideOpen(true)}>
        <Icon name="message" className="size-4" />
        <span className="sr-only @5xl:not-sr-only">{t("guide.open")}</span>
      </button> : null}
    </div></div>}>
      {children}
      {guideOpen ? <LtzGuideDrawer onClose={() => setGuideOpen(false)} /> : null}
    </ConsentGate>
  </>;
}
