"use client";

import type { ReactNode } from "react";
import { useSocialCounts } from "../hooks/use-social-data";
import { SocialAnnouncerProvider } from "./social-announcer";
import { SocialTabs, type SocialSection } from "./social-tabs";

type SocialPageProps = {
  section: SocialSection;
  title: string;
  heroAction?: ReactNode;
  /** Sağ sütun (masaüstü) / ana içeriğin altı (mobil). */
  aside: ReactNode;
  asideLabel: string;
  children: ReactNode;
};

/**
 * Dört sosyal sayfanın ortak iskeleti: görünmez başlık, altında iki sütun.
 * Sol: sekmeler + sayfa içeriği; sağ: yardımcı paneller. `lg` altında sağ sütun içeriğin altına iner (yatay taşma yok).
 */
export function SocialPage({
  section,
  title,
  heroAction,
  aside,
  asideLabel,
  children
}: SocialPageProps) {
  const counts = useSocialCounts();
  return (
    <SocialAnnouncerProvider>
      <div className="ltz-rounded space-y-5">
        <h1 className="sr-only">{title}</h1>
        <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,1fr)_20rem] xl:grid-cols-[minmax(0,1fr)_23rem]">
          <div className="min-w-0 space-y-4">
            {heroAction ? <div className="flex justify-end max-sm:*:w-full">{heroAction}</div> : null}
            <SocialTabs active={section} counts={counts.data} />
            {children}
          </div>
          <aside aria-label={asideLabel} className="min-w-0 space-y-5">
            {aside}
          </aside>
        </div>
      </div>
    </SocialAnnouncerProvider>
  );
}
