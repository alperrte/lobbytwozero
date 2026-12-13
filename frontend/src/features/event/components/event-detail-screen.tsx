"use client";

import { useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useGames, useUsers } from "../hooks/use-directory";
import { useNow } from "../hooks/use-now";
import { useResource } from "../hooks/use-resource";
import { useViewer } from "../hooks/use-viewer";
import { cancelEvent, fetchEvent, joinEvent, leaveEvent } from "../services/event-api";
import { statusOf } from "../services/event-errors";
import { dayKey, phaseOf, type EventPhase } from "../services/event-time";
import type { EventDetail } from "../types/event.types";
import { EventCover } from "./event-art";
import { coverOf, usePlatformLabels } from "./event-card";
import { EventParticipants } from "./event-participants";
import { EventPollSection } from "./event-poll";
import {
  ActionError,
  CapacityLine,
  EmptyState,
  ErrorState,
  PersonLine,
  PhaseBadge,
  RegistrationBadge,
  SectionHeading,
  SignInRequired,
  SuccessNote,
  TypeBadge,
  focusRing,
  panel,
  useDates
} from "./event-ui";

export type Notice = "joined" | "left" | "cancelled" | "saved" | "created" | null;

/**
 * Etkinlik detayı (EVT-03): başlık ve katılım eylemi, geniş görsel, bilgi kartları (zaman, oyun, katılımcı, düzenleyen, durum),
 * açıklama, oylama (EVT-20), katılımcılar (EVT-12) ve düzenleyici eylemleri (EVT-14/15). Oylama etkinliğinde oylama ana sütuna,
 * açıklama yan sütuna geçer. Katıl düğmesinin TEK kaynağı sunucunun `joinable` alanıdır; başarı yalnız sunucu onayından sonra
 * gösterilir ve ardından etkinlik yeniden okunur (sayaç ve kalan kontenjan sunucudan gelir).
 */
export function EventDetailScreen({ eventId, initialNotice = null }: { eventId: string; initialNotice?: Notice }) {
  const t = useTranslations("Event.detail");
  const tState = useTranslations("Event.state");
  const viewer = useViewer();
  const now = useNow();
  const resource = useResource(viewer.status === "authenticated" ? `event:${eventId}` : null, (signal) => fetchEvent(eventId, signal));
  const [notice, setNotice] = useState<Notice>(initialNotice);
  const [participantsRevision, setParticipantsRevision] = useState(0);

  if (viewer.status === "guest") return <SignInRequired headingLevel={1} />;
  if (viewer.status === "loading" || resource.loading) return <DetailSkeleton />;
  if (resource.error) {
    if (statusOf(resource.error) === 404) {
      return (
        <EmptyState icon="calendar" headingLevel={1} title={t("notFoundTitle")} description={t("notFoundDescription")}>
          <Link href="/events" className={buttonClass("secondary")}>{t("back")}</Link>
        </EmptyState>
      );
    }
    if (statusOf(resource.error) === 401) return <SignInRequired headingLevel={1} />;
    return <ErrorState error={resource.error} retry={resource.reload} title={tState("eventErrorTitle")} />;
  }
  const event = resource.data;
  if (!event) return null;

  return (
    <EventDetailView
      event={event}
      now={now}
      viewerId={viewer.accountId}
      isStaff={viewer.isStaff}
      notice={notice}
      onChanged={(next, kind) => {
        if (next) resource.set(next);
        else resource.reload();
        setNotice(kind);
        setParticipantsRevision((value) => value + 1);
      }}
      participantsRevision={participantsRevision}
    />
  );
}

function EventDetailView({
  event,
  now,
  viewerId,
  isStaff,
  notice,
  onChanged,
  participantsRevision
}: {
  event: EventDetail;
  now: number;
  viewerId: string | null;
  isStaff: boolean;
  notice: Notice;
  onChanged: (next: EventDetail | null, kind: Notice) => void;
  participantsRevision: number;
}) {
  const t = useTranslations("Event.detail");
  const phase = phaseOf(event, now);
  const isOrganizer = viewerId !== null && event.organizerId === viewerId;
  const game = useGames([event.gameId])(event.gameId);
  const registered = event.viewerParticipation !== null;
  const isPoll = event.type === "POLL";

  const about = (
    <section aria-labelledby="event-about" className={cn(panel, "p-5 sm:p-6")}>
      <SectionHeading id="event-about" icon="fileText" title={t("about")} />
      <p className="text-base leading-7 break-words whitespace-pre-line text-text-primary">{event.description}</p>
    </section>
  );

  return (
    <article>
      <nav aria-label={t("breadcrumb")} className="mb-3">
        <ol className="flex min-w-0 items-center gap-1.5 text-sm">
          <li className="shrink-0">
            <Link href="/events" className={cn("rounded-sm font-semibold text-text-secondary hover:text-text-primary", focusRing)}>
              {t("back")}
            </Link>
          </li>
          <li aria-hidden="true" className="shrink-0 text-brand-text">
            <Icon name="chevron" className="size-4 -rotate-90" />
          </li>
          <li aria-current="page" className="min-w-0 truncate font-semibold text-text-primary">
            {event.title}
          </li>
        </ol>
      </nav>

      <header className="mb-5 flex flex-wrap items-start justify-between gap-x-8 gap-y-4">
        <div className="min-w-0 flex-1 basis-[26rem]">
          <TypeBadge type={event.type} />
          <h1 className="mt-3 font-display text-3xl leading-tight font-bold break-words text-text-primary sm:text-4xl">{event.title}</h1>
        </div>
        <ParticipationActions event={event} phase={phase} isOrganizer={isOrganizer} onChanged={onChanged} />
      </header>

      {notice ? (
        <div className="mb-5">
          <SuccessNote>{t(`notice.${notice}`)}</SuccessNote>
        </div>
      ) : null}

      <EventCover
        type={event.type}
        coverUrl={coverOf(game)}
        emblem="lg"
        priority
        sizes="(min-width: 1024px) 75vw, 100vw"
        className="ltz-evt-clip mb-5 h-48 rounded-panel border border-border sm:h-64 lg:h-72"
      />

      <InfoTiles event={event} phase={phase} isOrganizer={isOrganizer} game={game} />

      <div className="mt-5 grid gap-5 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start xl:grid-cols-[minmax(0,1fr)_24rem]">
        <div className="min-w-0 space-y-5">{isPoll ? <EventPollSection eventId={event.id} phase={phase} isOrganizer={isOrganizer} /> : about}</div>
        <aside aria-label={t("sidebar")} className="min-w-0 space-y-5">
          {isPoll ? about : null}
          <EventParticipants eventId={event.id} allowed={isOrganizer || registered || isStaff} revision={participantsRevision} />
          {isOrganizer ? <OrganizerActions event={event} phase={phase} onChanged={onChanged} /> : null}
        </aside>
      </div>
    </article>
  );
}

/** Bilgi kartları. Her bilgi bir kez yazılır: başlıkta yalnız tür rozeti, durum burada. */
function InfoTiles({ event, phase, isOrganizer, game }: { event: EventDetail; phase: EventPhase; isOrganizer: boolean; game: ReturnType<ReturnType<typeof useGames>> }) {
  const t = useTranslations("Event.detail");
  const dates = useDates();
  const platforms = usePlatformLabels();
  const organizer = useUsers([event.organizerId])(event.organizerId);
  const sameDay = dayKey(new Date(event.startsAt)) === dayKey(new Date(event.endsAt));
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;

  return (
    <dl className="grid gap-3 min-[480px]:grid-cols-2 md:grid-cols-3 xl:grid-cols-5">
      <Tile icon="calendar" label={t("info.when")}>
        <p className="font-display text-base font-semibold text-text-primary">
          <time dateTime={event.startsAt}>{dates.longDate(event.startsAt)}</time>
        </p>
        <p className="text-sm text-text-secondary tabular-nums">
          {sameDay ? (
            dates.timeRange(event.startsAt, event.endsAt)
          ) : (
            <>
              {dates.time(event.startsAt)} <span aria-hidden="true">–</span>
              <span className="sr-only"> {t("until")} </span> <time dateTime={event.endsAt}>{dates.shortDateTime(event.endsAt)}</time>
            </>
          )}
        </p>
        <p className="mt-0.5 text-xs text-text-secondary">{t("info.zone", { zone })}</p>
      </Tile>
      <Tile icon="gamepad" label={t("game")}>
        <p className="truncate font-display text-base font-semibold text-text-primary">
          {!event.gameId ? (
            <span className="text-text-secondary">{t("noGame")}</span>
          ) : game.state === "found" ? (
            <Link href={{ pathname: "/games/[gameId]", params: { gameId: game.value.gameId } }} className={cn("rounded-sm hover:underline", focusRing)}>
              {game.value.title}
            </Link>
          ) : game.state === "loading" ? (
            t("gameLoading")
          ) : (
            t("gameUnknown")
          )}
        </p>
        <p className="text-sm text-text-secondary">
          <span className="sr-only">{t("platforms")}: </span>
          {event.platforms.length > 0 ? platforms(event.platforms) : t("noPlatforms")}
        </p>
      </Tile>
      <Tile icon="users" label={t("info.participants")}>
        <CapacityLine participantCount={event.participantCount} capacity={event.capacity} remainingCapacity={event.remainingCapacity} open={phase === "upcoming" || phase === "ongoing"} icon={false} />
      </Tile>
      <Tile icon="user" label={t("organizer")}>
        <PersonLine userId={event.organizerId} lookup={organizer} meta={isOrganizer ? <span className="font-semibold text-brand-text">{t("you")}</span> : null} />
      </Tile>
      <Tile icon="info" label={t("info.status")}>
        <div className="flex flex-wrap gap-1.5">
          <PhaseBadge phase={phase} />
          <RegistrationBadge status={event.viewerParticipation} phase={phase} />
        </div>
      </Tile>
    </dl>
  );
}

function Tile({ icon, label, children }: { icon: IconName; label: string; children: ReactNode }) {
  return (
    <div className={cn(panel, "min-w-0 p-4")}>
      <dt className="mb-2 flex items-center gap-2 text-xs font-semibold text-text-secondary">
        <span aria-hidden="true" className="flex size-7 shrink-0 items-center justify-center rounded-control border border-primary/35 bg-primary/10 text-brand-text">
          <Icon name={icon} className="size-4" />
        </span>
        {label}
      </dt>
      <dd className="min-w-0">{children}</dd>
    </div>
  );
}

/** Katılım eylemi (başlığın yanında, belirgin). Düğme metni ve görünürlüğü yalnız sunucu alanlarından ve zamandan türetilir. */
function ParticipationActions({ event, phase, isOrganizer, onChanged }: { event: EventDetail; phase: EventPhase; isOrganizer: boolean; onChanged: (next: EventDetail | null, kind: Notice) => void }) {
  const t = useTranslations("Event.participation");
  const join = useAction(() => joinEvent(event.id));
  const leave = useAction(() => leaveEvent(event.id));
  const [confirmLeave, setConfirmLeave] = useState(false);
  const active = event.viewerParticipation === "ACTIVE";
  // Bitmiş etkinlikten ayrılma reddedilir (409 EVENT_NOT_OPEN); süren etkinlikten ayrılma serbesttir.
  const canLeave = active && (phase === "upcoming" || phase === "ongoing");
  const full = event.capacity !== null && event.remainingCapacity === 0;

  let reason: string | null = null;
  if (!event.joinable && !event.viewerParticipation && !isOrganizer) {
    reason = phase === "cancelled" ? t("closedCancelled") : phase === "ended" ? t("closedEnded") : full ? t("closedFull") : t("closed");
  }

  return (
    <section aria-labelledby="event-participation" className="w-full space-y-2.5 sm:w-72">
      <h2 id="event-participation" className="sr-only">{t("title")}</h2>
      {event.joinable && !isOrganizer ? (
        <button
          type="button"
          className={buttonClass("primary", "md", "h-12 w-full text-base")}
          disabled={join.pending}
          aria-busy={join.pending}
          onClick={async () => {
            const result = await join.run();
            if (result.ok) onChanged(null, "joined");
          }}
        >
          <Icon name="userPlus" className="size-5" />
          {join.pending ? t("joining") : t("join")}
        </button>
      ) : null}
      {canLeave ? (
        <button
          type="button"
          className={buttonClass("secondary", "md", "h-11 w-full")}
          onClick={() => {
            leave.clearError();
            setConfirmLeave(true);
          }}
        >
          <Icon name="userMinus" className="size-4" />
          {t("leave")}
        </button>
      ) : null}

      {isOrganizer ? (
        <p className="flex items-center gap-1.5 text-sm text-text-secondary">
          <Icon name="user" className="size-4 shrink-0 text-brand-text" />
          {t("organizerNote")}
        </p>
      ) : event.viewerParticipation ? (
        <p className="flex items-center gap-1.5 text-sm font-semibold text-text-primary">
          <Icon name="userCheck" className="size-4 shrink-0 text-success" />
          {phase === "ended" ? t("registeredPast") : t("registered")}
        </p>
      ) : null}
      {reason ? <p className="text-sm text-text-secondary">{reason}</p> : null}
      <ActionError error={join.error} operation="join" />
      <ActionError error={leave.error} operation="leave" />

      {confirmLeave ? (
        <ConfirmDialog
          title={t("leaveTitle")}
          description={t("leaveDescription")}
          confirmLabel={leave.pending ? t("leaving") : t("leaveConfirm")}
          cancelLabel={t("keep")}
          tone="danger"
          busy={leave.pending}
          onCancel={() => setConfirmLeave(false)}
          onConfirm={async () => {
            const result = await leave.run();
            if (!result.ok && result.skipped) return;
            setConfirmLeave(false);
            if (result.ok) onChanged(null, "left");
          }}
        />
      ) : null}
    </section>
  );
}

/** Düzenleyici eylemleri: güncelleme yalnız başlamadan (EVT-14), iptal bitene kadar (EVT-15). Yönetici/moderatör iptali yoktur. */
function OrganizerActions({ event, phase, onChanged }: { event: EventDetail; phase: EventPhase; onChanged: (next: EventDetail | null, kind: Notice) => void }) {
  const t = useTranslations("Event.manage");
  const cancel = useAction(() => cancelEvent(event.id));
  const [confirming, setConfirming] = useState(false);
  const canEdit = phase === "upcoming";
  const canCancel = phase === "upcoming" || phase === "ongoing";
  if (!canEdit && !canCancel) return null;

  return (
    <section aria-labelledby="event-manage" className={cn(panel, "p-4 sm:p-5")}>
      <SectionHeading id="event-manage" icon="settings" title={t("title")} />
      <div className="grid gap-2 min-[420px]:grid-cols-2 lg:grid-cols-1 xl:grid-cols-2">
        {canEdit ? (
          <Link href={{ pathname: "/events/[eventId]/edit", params: { eventId: event.id } }} className={buttonClass("secondary", "md", "w-full")}>
            <Icon name="pencil" className="size-4" />
            {t("edit")}
          </Link>
        ) : null}
        {canCancel ? (
          <button
            type="button"
            className={buttonClass("secondary", "md", "w-full border-primary/60 text-brand-text hover:border-primary")}
            onClick={() => {
              cancel.clearError();
              setConfirming(true);
            }}
          >
            <Icon name="ban" className="size-4" />
            {t("cancel")}
          </button>
        ) : null}
      </div>
      {!canEdit ? <p className="mt-3 text-xs text-text-secondary">{t("editClosed")}</p> : null}
      <ActionError error={cancel.error} operation="cancel" className="mt-3" />
      {confirming ? (
        <ConfirmDialog
          title={t("cancelTitle")}
          description={t("cancelDescription", { count: event.participantCount })}
          confirmLabel={cancel.pending ? t("cancelling") : t("cancelConfirm")}
          cancelLabel={t("keep")}
          tone="danger"
          busy={cancel.pending}
          onCancel={() => setConfirming(false)}
          onConfirm={async () => {
            const result = await cancel.run();
            if (!result.ok && result.skipped) return;
            setConfirming(false);
            if (result.ok) onChanged(result.value, "cancelled");
          }}
        />
      ) : null}
    </section>
  );
}

function DetailSkeleton() {
  const t = useTranslations("Event.state");
  return (
    <div role="status" className="space-y-5 motion-safe:animate-pulse">
      <span className="sr-only">{t("loading")}</span>
      <div aria-hidden="true" className="h-4 w-40 rounded-control bg-surface-elevated" />
      <div aria-hidden="true" className="h-9 w-2/3 rounded-control bg-surface-elevated" />
      <div aria-hidden="true" className="h-56 rounded-panel bg-surface-elevated sm:h-72" />
      <div aria-hidden="true" className="grid gap-3 md:grid-cols-3 xl:grid-cols-5">
        {Array.from({ length: 5 }, (_, index) => (
          <div key={index} className={cn(panel, "h-24")} />
        ))}
      </div>
    </div>
  );
}
