"use client";

import { createContext, useContext, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { useSocialCounts } from "../hooks/use-social-data";
import { AddFriendDialog } from "./add-friend-dialog";
import { SocialAnnouncerProvider } from "./social-announcer";
import { SocialTabs, type SocialSection } from "./social-tabs";

type SocialPageProps = {
  section: SocialSection;
  title: string;
  /** Sağ sütun (masaüstü) / ana içeriğin altı (mobil). Verilmezse içerik tam genişliktedir. */
  aside?: ReactNode;
  asideLabel?: string;
  children: ReactNode;
};

const OpenAddFriendContext = createContext<() => void>(() => undefined);

/** Sayfa içinden (ör. boş liste) "Arkadaş Ekle" penceresini açar. */
export function useOpenAddFriend(): () => void {
  return useContext(OpenAddFriendContext);
}

/**
 * Dört sosyal sayfanın ortak iskeleti: görünmez başlık, sekmeler ve yanında "Arkadaş Ekle", altında sayfa içeriği.
 * `aside` varsa iki sütun olur; `lg` altında sağ sütun içeriğin altına iner (yatay taşma yok).
 */
export function SocialPage({ section, title, aside, asideLabel, children }: SocialPageProps) {
  const t = useTranslations("Social");
  const counts = useSocialCounts();
  const [adding, setAdding] = useState(false);
  return (
    <SocialAnnouncerProvider>
      <OpenAddFriendContext.Provider value={() => setAdding(true)}>
        <div className="ltz-rounded space-y-5">
          <h1 className="sr-only">{title}</h1>
          <div className="flex flex-col gap-2 lg:flex-row lg:items-start">
            <div className="min-w-0 flex-1">
              <SocialTabs active={section} counts={counts.data} />
            </div>
            <button type="button" onClick={() => setAdding(true)} className={buttonClass("primary", "md", "h-12 shrink-0 px-5")}>
              <Icon name="userPlus" className="size-5" />
              {t("hero.addFriend")}
            </button>
          </div>
          <div className={cn("grid items-start gap-5", aside ? "lg:grid-cols-[minmax(0,1fr)_20rem] xl:grid-cols-[minmax(0,1fr)_23rem]" : "")}>
            <div className="min-w-0 space-y-4">{children}</div>
            {aside ? (
              <aside aria-label={asideLabel} className="min-w-0 space-y-5">
                {aside}
              </aside>
            ) : null}
          </div>
          {adding ? <AddFriendDialog onClose={() => setAdding(false)} /> : null}
        </div>
      </OpenAddFriendContext.Provider>
    </SocialAnnouncerProvider>
  );
}
