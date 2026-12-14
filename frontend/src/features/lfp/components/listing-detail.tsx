"use client";

import { useTranslations } from "next-intl";
import { GameCover } from "@/features/game/components/game-cover";
import { Avatar } from "@/shared/components/ui/avatar";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import type { GameVisual, Listing, Owner } from "../types/lfp.types";
import { ListingAction } from "./listing-action";
import { Chip, StatusBadge, useListingTime, usePlatformLabel } from "./listing-parts";

type ListingDetailProps = {
  listing: Listing;
  owner: Owner;
  game: GameVisual;
  /** Verilmezse eylem gösterilmez (İlanlarım'daki detay). */
  action?: { mine: boolean; contacting: boolean; contactError: string | null; onContact: (listing: Listing) => void };
};

/** İlan detayı (pencere içeriği): kapak, sahip, etiketler, açıklamanın tamamı ve etiketli bilgi kutuları. */
export function ListingDetail({ listing, owner, game, action }: Readonly<ListingDetailProps>) {
  const t = useTranslations("Lfp");
  const platform = usePlatformLabel();
  const time = useListingTime();
  const facts: { icon: IconName; label: string; value: string }[] = [
    { icon: "usersRound", label: t("detail.players"), value: t("card.players", { count: listing.playersNeeded }) },
    { icon: "calendar", label: t("detail.playTime"), value: time.playTime(listing) },
    { icon: listing.micRequired ? "volume" : "volumeOff", label: t("detail.mic"), value: listing.micRequired ? t("card.micRequired") : t("card.micOptional") },
    { icon: "clock", label: t("detail.expires"), value: time.short(listing.expiresAt) }
  ];

  return (
    <div className="space-y-4">
      <GameCover url={game.coverUrl} title={game.title} className="h-36 w-full shrink-0 rounded-panel sm:h-44" />
      <div className="flex items-center gap-3">
        <Avatar seed={owner.userId} imageUrl={owner.avatarUrl} name={owner.avatarName ?? owner.name} size="md" ring className="shrink-0" />
        <div className="min-w-0 flex-1">
          <p className="truncate font-semibold text-text-primary">{owner.name}</p>
          {owner.handle ? <p className="truncate text-sm text-text-secondary">{owner.handle}</p> : null}
        </div>
        <StatusBadge status={listing.status} className="shrink-0" />
      </div>
      <div className="space-y-2">
        <h3 className="font-display text-2xl font-semibold leading-tight text-text-primary [overflow-wrap:anywhere]">{listing.gameTitle}</h3>
        <ul aria-label={t("card.details")} className="flex flex-wrap gap-1.5">
          {listing.platform ? <li className="max-w-full"><Chip icon="desktop">{platform(listing.platform)}</Chip></li> : null}
          <li className="max-w-full">
            <Chip icon="chart" muted={!listing.skillLevel}>{listing.skillLevel ?? t("card.anyLevel")}</Chip>
          </li>
          {listing.roles.map((role) => (
            <li key={role} className="max-w-full"><Chip icon="users">{role}</Chip></li>
          ))}
        </ul>
      </div>
      <p className="whitespace-pre-line rounded-panel bg-surface-elevated p-4 text-sm leading-6 text-text-primary [overflow-wrap:anywhere]">{listing.description}</p>
      <dl className="grid gap-3 sm:grid-cols-2">
        {facts.map((fact) => (
          <div key={fact.label} className="flex items-center gap-3 rounded-panel border border-border px-3 py-2.5">
            <Icon name={fact.icon} className="size-5 shrink-0 text-brand-text" />
            <div className="min-w-0">
              <dt className="text-xs text-text-secondary">{fact.label}</dt>
              <dd className="truncate text-sm font-medium text-text-primary">{fact.value}</dd>
            </div>
          </div>
        ))}
      </dl>
      {action ? (
        <div className="flex flex-col items-end gap-2">
          <ListingAction listing={listing} owner={owner} {...action} />
        </div>
      ) : null}
    </div>
  );
}
