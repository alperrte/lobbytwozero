"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { GameCover } from "@/features/game/components/game-cover";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import type { GameVisual, Listing, Owner } from "../types/lfp.types";
import { ListingAction } from "./listing-action";
import { Chip, Meta, StatusBadge, useListingTime, usePlatformLabel } from "./listing-parts";

type ListingCardProps = {
  listing: Listing;
  owner: Owner;
  game: GameVisual;
  mine: boolean;
  contacting: boolean;
  contactError: string | null;
  onContact: (listing: Listing) => void;
  /** `preview`: form önizlemesi (eylem pasif, "Önizleme" etiketli); `static`: eylem düğmesi yok (ilan detayı). */
  variant?: "default" | "preview" | "static";
  /** `list`: geniş alanda kapak solda, içerik sağdadır. */
  layout?: "grid" | "list";
  /** Verilirse kartın tamamı detayı açar (eylem düğmeleri kendi işini yapar). */
  onOpen?: (listing: Listing) => void;
};

/**
 * İlan kartı (11.01): oyun kapağı, sahip, oyun adı, platform/seviye/rol etiketleri, açıklama ve alt bilgi satırı (aranan oyuncu,
 * oyun zamanı, mikrofon, ilan bitişi). Başkasının ilanında "Mesaj Gönder", kendi ilanında "Düzenle" vardır. Açıklama düz metindir.
 */
export function ListingCard({ listing, owner, game, mine, contacting, contactError, onContact, variant = "default", layout = "grid", onOpen }: Readonly<ListingCardProps>) {
  const t = useTranslations("Lfp");
  const platform = usePlatformLabel();
  const time = useListingTime();
  const titleId = useId();
  const list = layout === "list";

  return (
    <article
      aria-labelledby={titleId}
      className="group @container relative flex w-full min-w-0 flex-col overflow-hidden rounded-panel border border-border bg-surface transition-colors duration-150 hover:border-primary/45 motion-reduce:transition-none"
    >
      <div className={cn("flex flex-1 flex-col", list && "@2xl:flex-row")}>
      <GameCover url={game.coverUrl} title={game.title} className={cn("h-20 w-full shrink-0", list && "@2xl:aspect-auto @2xl:h-auto @2xl:w-48")}>
        <div aria-hidden="true" className={cn("absolute inset-0 bg-gradient-to-t from-surface/80 to-transparent", list && "@2xl:hidden")} />
      </GameCover>
      <div className="flex min-w-0 flex-1 flex-col gap-2.5 px-3 pb-3">
        <div className="flex items-start gap-3">
          <Avatar seed={owner.userId} imageUrl={owner.avatarUrl} name={owner.avatarName ?? owner.name} size="md" ring className={cn("relative -mt-5 shrink-0 bg-surface", list && "@2xl:mt-3")} />
          <div className="min-w-0 flex-1 space-y-1.5 pt-2">
            <div className="flex items-center justify-between gap-2">
              <p className="truncate text-sm font-semibold text-text-primary">
                {owner.name}
                {owner.handle ? <span className="ms-1.5 font-normal text-text-secondary">{owner.handle}</span> : null}
              </p>
              <StatusBadge status={listing.status} className="shrink-0" />
            </div>
            <h3 id={titleId} className="truncate font-display text-base font-semibold leading-snug text-text-primary">
              {onOpen ? (
                <button
                  type="button"
                  onClick={() => onOpen(listing)}
                  className="max-w-full truncate text-start align-bottom after:absolute after:inset-0 after:content-[''] focus-visible:outline-2 focus-visible:outline-focus"
                >
                  {listing.gameTitle}
                </button>
              ) : (
                listing.gameTitle
              )}
            </h3>
          </div>
        </div>
        {/* Tek satır: kart yüksekliği etiket sayısına göre değişmesin; kalan roller sayıyla, tamamı detayda. */}
        <ul aria-label={t("card.details")} className="flex h-7 flex-nowrap gap-1.5 overflow-hidden">
          {listing.platform ? <li className="shrink-0"><Chip icon="desktop">{platform(listing.platform)}</Chip></li> : null}
          {listing.roles.slice(0, 1).map((role) => (
            <li key={role} className="min-w-0"><Chip icon="users">{role}</Chip></li>
          ))}
          {listing.skillLevel ? <li className="min-w-0"><Chip icon="chart">{listing.skillLevel}</Chip></li> : null}
          {listing.roles.length > 1 ? <li className="shrink-0"><Chip muted>+{listing.roles.length - 1}</Chip></li> : null}
        </ul>
        <p className="line-clamp-2 min-h-10 whitespace-pre-line text-sm text-text-secondary [overflow-wrap:anywhere]">{listing.description}</p>
        <div className="mt-auto grid grid-cols-2 gap-x-3 gap-y-1.5 border-t border-border/70 pt-2.5">
          <Meta icon="calendar">{time.playTime(listing)}</Meta>
          <Meta icon="usersRound">{t("card.players", { count: listing.playersNeeded })}</Meta>
          <Meta icon={listing.micRequired ? "volume" : "volumeOff"}>{listing.micRequired ? t("card.micRequired") : t("card.micOptional")}</Meta>
          <Meta icon="clock">{t("card.expires", { time: time.short(listing.expiresAt) })}</Meta>
        </div>
        {variant === "static" ? null : variant === "preview" ? (
          <span aria-disabled="true" className={buttonClass("secondary", "md", cn("w-full cursor-default opacity-70", list && "@2xl:w-auto @2xl:self-end"))}>
            <Icon name="send" className="size-5" />
            {t("actions.message")}
            <span className="rounded-full bg-surface px-2 py-0.5 text-[0.6875rem] text-text-secondary">{t("form.previewBadge")}</span>
          </span>
        ) : (
          <ListingAction
            listing={listing}
            owner={owner}
            mine={mine}
            contacting={contacting}
            contactError={contactError}
            onContact={onContact}
            className={cn("w-full", list && "@2xl:w-auto @2xl:self-end")}
          />
        )}
      </div>
      </div>
    </article>
  );
}
