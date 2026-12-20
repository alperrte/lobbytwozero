"use client";

import { useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import type { Lookup } from "../hooks/use-directory";
import { fetchEvent, joinEvent } from "../services/event-api";
import { dayKey, phaseOf, type EventPhase } from "../services/event-time";
import type { EventDetail, EventPlatform, EventSummary, GameCard, UserCard } from "../types/event.types";
import { EventCover } from "./event-art";
import { ActionError, Chip, MetaStat, PhaseBadge, RegistrationBadge, TypeBadge, focusRing, panel, useDates, useUserLabel } from "./event-ui";

/** Platform kodlarını etkin dildeki görünen adlarına eşler. */
export function usePlatformLabels() {
  const t = useTranslations("Event.platform");
  return (platforms: readonly EventPlatform[]) => platforms.map((platform) => t(platform)).join(", ");
}

/** Yalnız oyun kartı çözüldüğünde kapak adresini döndürür. */
export function coverOf(game: Lookup<GameCard> | null): string | null {
  return game?.state === "found" ? game.value.coverUrl : null;
}

/** Tarih, saat ve katılımcı üçlüsü (kart, takvim paneli ve önizleme aynı dili konuşur). */
export function EventStats({ startsAt, endsAt, participantCount, capacity, remainingCapacity, open }: {
  startsAt: string;
  endsAt: string;
  participantCount: number;
  capacity: number | null;
  remainingCapacity: number | null;
  open: boolean;
}) {
  const t = useTranslations("Event.card");
  const dates = useDates();
  const sameDay = dayKey(new Date(startsAt)) === dayKey(new Date(endsAt));
  const full = open && capacity !== null && remainingCapacity === 0;
  return (
    <div className="grid grid-cols-3 gap-2 border-y border-border py-3">
      <MetaStat
        icon={<Icon name="calendar" className="size-4" />}
        value={<time dateTime={startsAt}>{dates.shortDate(startsAt)}</time>}
        caption={dates.weekday(startsAt)}
      />
      <MetaStat
        icon={<Icon name="clock" className="size-4" />}
        value={dates.time(startsAt)}
        caption={t("endsAt", { time: sameDay ? dates.time(endsAt) : dates.shortDateTime(endsAt) })}
      />
      <MetaStat
        icon={<Icon name="users" className="size-4" />}
        value={capacity === null ? participantCount : t("capacityValue", { count: participantCount, capacity })}
        caption={full ? <span className="font-semibold text-warning">{t("full")}</span> : capacity === null ? t("participantsUnlimited") : t("participants")}
      />
    </div>
  );
}

/**
 * Etkinlik kartı: kapak (oyun kapağı ya da tür sahnesi) üzerinde tür ve durum rozetleri, başlık (detaya bağlantı; tüm kartı
 * kaplar), tarih/saat/katılımcı, oyun, platform ve düzenleyici. Açıklama liste yanıtında yoktur. Eylemler `actions` ile gelir.
 */
export function EventCard({
  event,
  game,
  organizer,
  now,
  viewerId,
  actions,
  headingLevel = 3
}: {
  event: EventSummary;
  game: Lookup<GameCard> | null;
  organizer: Lookup<UserCard>;
  now: number;
  viewerId?: string | null;
  actions?: ReactNode;
  headingLevel?: 2 | 3;
}) {
  const t = useTranslations("Event.card");
  const platforms = usePlatformLabels();
  const organizerLabel = useUserLabel()(organizer);
  const phase = phaseOf(event, now);
  const Heading = headingLevel === 2 ? "h2" : "h3";
  const gameTitle = game?.state === "found" ? game.value.title : game?.state === "loading" ? null : game ? t("gameUnknown") : null;
  const isOrganizer = !!viewerId && event.organizerId === viewerId;

  return (
    <article className={cn(panel, "group flex h-full flex-col overflow-hidden transition-colors hover:border-control-border")}>
      <EventCover type={event.type} coverUrl={coverOf(game)} className="aspect-[16/8] border-b border-border">
        <div className="absolute inset-x-0 top-0 flex items-start justify-between gap-2 p-3">
          <TypeBadge type={event.type} solid />
          <PhaseBadge phase={phase} solid />
        </div>
      </EventCover>
      <div className="flex flex-1 flex-col gap-3 p-4">
        <div className="space-y-2">
          {event.viewerParticipation || isOrganizer ? (
            <div className="flex flex-wrap gap-1.5">
              <RegistrationBadge status={event.viewerParticipation} phase={phase} />
              {isOrganizer ? (
                <Chip tone="brand">
                  <Icon name="user" className="size-3.5" />
                  {t("yours")}
                </Chip>
              ) : null}
            </div>
          ) : null}
          <Heading className="font-display text-lg leading-snug font-semibold text-text-primary">
            <Link
              href={{ pathname: "/events/[eventId]", params: { eventId: event.id } }}
              className={cn("rounded-sm break-words group-hover:text-brand-text", focusRing)}
            >
              {event.title}
            </Link>
          </Heading>
        </div>
        <EventStats
          startsAt={event.startsAt}
          endsAt={event.endsAt}
          participantCount={event.participantCount}
          capacity={event.capacity}
          remainingCapacity={event.remainingCapacity}
          open={phase === "upcoming" || phase === "ongoing"}
        />
        <dl className="space-y-1.5 text-sm text-text-secondary">
          {event.gameId ? (
            <div className="flex min-w-0 items-center gap-2">
              <dt className="sr-only">{t("game")}</dt>
              <Icon name="gamepad" className="size-4 shrink-0" />
              <dd className={cn("truncate font-medium text-text-primary", gameTitle === null && "motion-safe:animate-pulse")}>{gameTitle ?? t("gameLoading")}</dd>
            </div>
          ) : null}
          {event.platforms.length > 0 ? (
            <div className="flex min-w-0 items-center gap-2">
              <dt className="sr-only">{t("platforms")}</dt>
              <Icon name="desktop" className="size-4 shrink-0" />
              <dd className="truncate">{platforms(event.platforms)}</dd>
            </div>
          ) : null}
          <div className="flex min-w-0 items-center gap-2">
            <dt className="sr-only">{t("organizer")}</dt>
            <Icon name="user" className="size-4 shrink-0" />
            <dd className="truncate">{organizerLabel}</dd>
          </div>
        </dl>
        {actions ? <div className="mt-auto pt-1">{actions}</div> : null}
      </div>
    </article>
  );
}

/**
 * Kart eylemleri: Katıl (yalnız sunucunun `joinable` alanı açar; düzenleyiciye gösterilmez) ve Detaylar. Kayıt başarılı olunca
 * etkinlik sunucudan yeniden okunur ve `onJoined` ile iletilir; okunamazsa `null` gelir ve çağıran listeyi yeniler.
 */
export function EventCardActions({ event, phase, viewerId, onJoined }: { event: EventSummary; phase: EventPhase; viewerId: string | null; onJoined?: (next: EventDetail | null) => void }) {
  const t = useTranslations("Event.card");
  const tJoin = useTranslations("Event.participation");
  const join = useAction(() => joinEvent(event.id));
  const [joined, setJoined] = useState(false);
  const isOrganizer = !!viewerId && event.organizerId === viewerId;
  const canJoin = event.joinable && !isOrganizer && !!onJoined;
  const full = event.capacity !== null && event.remainingCapacity === 0;
  const closedReason =
    !event.joinable && !event.viewerParticipation && !isOrganizer && (phase === "upcoming" || phase === "ongoing") && full ? tJoin("closedFull") : null;

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap gap-2">
        {canJoin ? (
          <button
            type="button"
            className={buttonClass("primary", "md", "flex-1 basis-28")}
            disabled={join.pending}
            aria-busy={join.pending}
            onClick={async () => {
              const result = await join.run();
              if (!result.ok) return;
              setJoined(true);
              try {
                onJoined?.(await fetchEvent(event.id));
              } catch {
                onJoined?.(null);
              }
            }}
          >
            <Icon name="userPlus" className="size-4" />
            {join.pending ? tJoin("joining") : tJoin("join")}
          </button>
        ) : null}
        <Link
          href={{ pathname: "/events/[eventId]", params: { eventId: event.id } }}
          className={cn(buttonClass("secondary", "md", "flex-1 basis-28 hover:border-primary"), "border-primary/45")}
        >
          {t("details")}
          <span className="sr-only">: {event.title}</span>
          <Icon name="chevron" className="size-4 -rotate-90" />
        </Link>
      </div>
      {closedReason ? <p className="text-xs text-text-secondary">{closedReason}</p> : null}
      {joined ? (
        <p role="status" className="sr-only">
          {t("joined")}
        </p>
      ) : null}
      <ActionError error={join.error} operation="join" />
    </div>
  );
}
