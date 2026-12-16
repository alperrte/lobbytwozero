"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import type { FriendView } from "../types/social.types";
import { ProfileNameLink } from "./profile-name-link";
import { PersonActionsMenu, type FriendIntent } from "./person-actions-menu";
import { usePerson } from "./use-person";

export type { FriendIntent };

type FriendCardProps = {
  view: FriendView;
  disabled?: boolean;
  /** Bilinmiyorsa verilmez; durum yazılmaz. */
  online?: boolean;
  onIntent: (intent: FriendIntent, view: FriendView) => void;
};

/**
 * Arkadaş kartı: avatar, ad, kullanıcı adı ve işlemler.
 * "Mesaj Gönder" mesajlar sayfasında bu kişiyle birebir sohbeti açar (varsa mevcut sohbet). "Profili Gör" herkese açık
 * oyuncu profiline gider.
 */
export function FriendCard({ view, disabled = false, online, onIntent }: FriendCardProps) {
  const t = useTranslations("Social");
  const { profile } = view;
  const person = usePerson()(profile);
  const nameId = useId();

  return (
    <article
      aria-labelledby={nameId}
      className="group relative flex min-w-0 flex-1 flex-col items-center gap-2 rounded-panel border border-border bg-surface p-3 text-center transition-colors duration-150 hover:border-primary/45 motion-reduce:transition-none"
    >
      <Avatar seed={profile.avatarSeed} imageUrl={person.avatarUrl} name={person.name} size="md" ring />
      <div className="w-full min-w-0">
        <h3 id={nameId} className="truncate font-display text-base font-semibold text-text-primary">
          {/* `after:inset-0`: kartın tamamı profile gider; alttaki işlem düğmeleri üstte kalır. */}
          <ProfileNameLink userId={profile.userId} className="after:absolute after:inset-0 after:rounded-panel">
            {person.name}
          </ProfileNameLink>
        </h3>
        {person.handle ? <p className="truncate text-xs text-text-secondary">{person.handle}</p> : null}
        {online === undefined ? null : (
          <p className="mt-1 inline-flex items-center gap-1.5 text-xs text-text-secondary">
            <span aria-hidden="true" className={cn("size-2 rounded-full", online ? "bg-success" : "bg-control-border")} />
            {online ? t("card.online") : t("card.offline")}
          </p>
        )}
      </div>
      <div className="relative mt-auto w-full pt-1">
        <Link
          href={{ pathname: "/messages", query: { to: profile.userId } }}
          aria-label={t("card.messageNamed", { name: person.name })}
          className={buttonClass("secondary", "sm", "w-full")}
        >
          <Icon name="message" className="size-4" />
          {t("card.message")}
        </Link>
      </div>
      <div className="absolute end-2 top-2">
        <PersonActionsMenu
          userId={profile.userId}
          name={person.name}
          disabled={disabled}
          onSelect={(intent) => onIntent(intent, view)}
        />
      </div>
    </article>
  );
}
