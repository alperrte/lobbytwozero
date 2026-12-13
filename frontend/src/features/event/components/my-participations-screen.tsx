"use client";

import { useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useGames, useUsers, type Lookup } from "../hooks/use-directory";
import { useNow } from "../hooks/use-now";
import { usePaged } from "../hooks/use-paged";
import { useViewer } from "../hooks/use-viewer";
import { fetchMyParticipations, leaveEvent } from "../services/event-api";
import { phaseOf, type EventPhase } from "../services/event-time";
import type { GameCard, HistoryState, MyParticipation, UserCard } from "../types/event.types";
import { EventCover, TypeIcon } from "./event-art";
import { coverOf } from "./event-card";
import { CreateEventButton, EventHeading, EventTabs } from "./event-frame";
import { ActionError, Chip, EmptyState, ErrorState, LoadMore, LoadingRows, PhaseBadge, SignInRequired, SuccessNote, TypeBadge, focusRing, panel, useDates, useUserLabel } from "./event-ui";

const STATES: readonly HistoryState[] = ["UPCOMING", "COMPLETED", "CANCELLED", "ALL"];

function parseState(value: string | null): HistoryState {
  return STATES.includes(value as HistoryState) ? (value as HistoryState) : "UPCOMING";
}

type Row = { item: MyParticipation; phase: EventPhase; game: Lookup<GameCard> | null; organizer: Lookup<UserCard> };

/**
 * Katılım geçmişi (EVT-23): yalnız kendi kayıtların. `status` kayıt durumudur, doğrulanmış fiilî katılım değildir ("Kayıtlıydın").
 * Ayrılıp yeniden kaydolan kullanıcıda aynı etkinlik birden çok kayıtla görünür. Yaklaşan sekmesi görselli yatay kartlardır ve
 * kayıttan ayrılma buradan da yapılabilir; diğer sekmeler tablo (mobilde liste). Ceza (EVT-10/11), hatırlatma ve bildirim tercihi
 * backend'de yoktur; burada gösterilmez.
 */
export function MyParticipationsScreen() {
  const t = useTranslations("Event.mine");
  const viewer = useViewer();
  const now = useNow();
  const params = useSearchParams();
  const state = parseState(params.get("state"));
  const [left, setLeft] = useState(false);
  const list = usePaged<MyParticipation>(viewer.status === "authenticated" ? `mine:${state}` : null, (item) => item.participationId, (page, signal) =>
    fetchMyParticipations(state, page, signal)
  );
  const games = useGames(list.items.map((item) => item.event.gameId));
  const users = useUsers(list.items.map((item) => item.event.organizerId));
  const rows: Row[] = list.items.map((item) => ({
    item,
    phase: phaseOf(item.event, now),
    game: item.event.gameId ? games(item.event.gameId) : null,
    organizer: users(item.event.organizerId)
  }));

  return (
    <>
      <EventHeading title={t("title")} description={t("description")} action={<CreateEventButton />} />
      <EventTabs />
      {viewer.status === "loading" ? (
        <LoadingRows />
      ) : viewer.status === "guest" ? (
        <SignInRequired />
      ) : (
        <>
          <nav aria-label={t("filterLabel")} className="mb-5 border-b border-border">
            <ul className="-mb-px flex gap-1 overflow-x-auto">
              {STATES.map((value) => (
                <li key={value} className="shrink-0">
                  <Link
                    href={{ pathname: "/events/mine", query: value === "UPCOMING" ? {} : { state: value } }}
                    aria-current={state === value ? "page" : undefined}
                    onClick={() => setLeft(false)}
                    className={cn(
                      "inline-flex min-h-11 items-center border-b-2 px-3.5 text-sm font-semibold transition-colors",
                      state === value ? "border-primary text-text-primary" : "border-transparent text-text-secondary hover:border-border hover:text-text-primary",
                      focusRing
                    )}
                  >
                    {t(`state.${value}`)}
                  </Link>
                </li>
              ))}
            </ul>
          </nav>
          {left ? (
            <div className="mb-4">
              <SuccessNote>{t("leftNotice")}</SuccessNote>
            </div>
          ) : null}
          {list.loading ? (
            <LoadingRows />
          ) : list.error ? (
            <ErrorState error={list.error} retry={list.reload} operation="history" title={t("errorTitle")} />
          ) : list.items.length === 0 ? (
            <EmptyState icon="userCheck" title={t(`empty.${state}`)}>
              <Link href="/events" className={buttonClass("secondary")}>
                <Icon name="calendar" className="size-4" />
                {t("browse")}
              </Link>
            </EmptyState>
          ) : (
            <>
              {state === "UPCOMING" ? (
                <ul className="space-y-4">
                  {rows.map((row) => (
                    <li key={row.item.participationId}>
                      <UpcomingCard
                        row={row}
                        onLeft={() => {
                          setLeft(true);
                          list.reload();
                        }}
                      />
                    </li>
                  ))}
                </ul>
              ) : (
                <HistoryTable rows={rows} />
              )}
              <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} operation="load" />
            </>
          )}
        </>
      )}
    </>
  );
}

/** Kaydın durumu: kaydın geçerli mi, sen mi iptal ettin, etkinlik mi iptal edildi. */
function RecordStatus({ item, phase }: { item: MyParticipation; phase: EventPhase }) {
  const t = useTranslations("Event.mine.status");
  switch (item.status) {
    case "ACTIVE":
    case "ATTENDED":
      return phase === "cancelled" ? (
        <Chip>
          <Icon name="ban" className="size-3.5" />
          {t("eventCancelled")}
        </Chip>
      ) : (
        <Chip tone="success">
          <Icon name="userCheck" className="size-3.5" />
          {phase === "ended" ? t("activePast") : t("active")}
        </Chip>
      );
    case "CANCELLED_BY_USER":
      return (
        <Chip>
          <Icon name="userMinus" className="size-3.5" />
          {t("left")}
        </Chip>
      );
    case "CANCELLED_BY_EVENT":
      return (
        <Chip>
          <Icon name="ban" className="size-3.5" />
          {t("eventCancelled")}
        </Chip>
      );
  }
}

function useRecordLine() {
  const t = useTranslations("Event.mine.record");
  const dates = useDates();
  return (item: MyParticipation) => {
    switch (item.status) {
      case "ACTIVE":
      case "ATTENDED":
        return t("current", { date: dates.date(item.joinedAt) });
      case "CANCELLED_BY_USER":
        return t("left", { date: item.cancelledAt ? dates.date(item.cancelledAt) : "" });
      case "CANCELLED_BY_EVENT":
        // Durum çipi ve etkinlik durumu bunu zaten söyler; ayrıca satır yazılmaz.
        return null;
    }
  };
}

function GameName({ game }: { game: Lookup<GameCard> | null }) {
  const t = useTranslations("Event.card");
  const tDetail = useTranslations("Event.detail");
  if (!game) return <span className="text-text-secondary">{tDetail("noGame")}</span>;
  if (game.state === "found") return <>{game.value.title}</>;
  return <span className="text-text-secondary">{game.state === "loading" ? t("gameLoading") : t("gameUnknown")}</span>;
}

/** Yaklaşan kayıt: solda kapak, ortada bilgiler, sağda kayıt durumu ve ayrılma. */
function UpcomingCard({ row, onLeft }: { row: Row; onLeft: () => void }) {
  const t = useTranslations("Event.mine");
  const tp = useTranslations("Event.participation");
  const tc = useTranslations("Event.card");
  const dates = useDates();
  const organizerLabel = useUserLabel()(row.organizer);
  const recordLine = useRecordLine();
  const leave = useAction(() => leaveEvent(row.item.event.id));
  const [confirm, setConfirm] = useState(false);
  const { item, phase } = row;
  const event = item.event;
  // Bitmiş etkinlikten ayrılma reddedilir (409 EVENT_NOT_OPEN); süren etkinlikten ayrılma serbesttir.
  const canLeave = item.status === "ACTIVE" && (phase === "upcoming" || phase === "ongoing");
  const titleId = `mine-${item.participationId}`;

  return (
    <article aria-labelledby={titleId} className={cn(panel, "grid overflow-hidden sm:grid-cols-[13rem_minmax(0,1fr)] lg:grid-cols-[15rem_minmax(0,1fr)_14rem]")}>
      <EventCover type={event.type} coverUrl={coverOf(row.game)} emblem="sm" className="aspect-[16/8] border-b border-border sm:aspect-auto sm:h-full sm:min-h-40 sm:border-e sm:border-b-0" sizes="(min-width: 1024px) 15rem, (min-width: 640px) 13rem, 100vw">
        <div className="absolute start-3 top-3">
          <PhaseBadge phase={phase} solid />
        </div>
      </EventCover>
      <div className="min-w-0 space-y-3 p-4 sm:p-5">
        <TypeBadge type={event.type} />
        <h2 id={titleId} className="font-display text-lg leading-snug font-semibold break-words text-text-primary sm:text-xl">
          <Link href={{ pathname: "/events/[eventId]", params: { eventId: event.id } }} className={cn("rounded-sm hover:text-brand-text", focusRing)}>
            {event.title}
          </Link>
        </h2>
        <dl className="grid gap-x-5 gap-y-2 text-sm sm:grid-cols-2">
          <div className="flex min-w-0 items-center gap-2">
            <dt className="sr-only">{t("column.date")}</dt>
            <Icon name="calendar" className="size-4 shrink-0 text-brand-text" />
            <dd className="min-w-0 truncate text-text-primary tabular-nums">
              <time dateTime={event.startsAt}>{dates.range(event.startsAt, event.endsAt)}</time>
            </dd>
          </div>
          <div className="flex min-w-0 items-center gap-2">
            <dt className="sr-only">{tc("game")}</dt>
            <Icon name="gamepad" className="size-4 shrink-0 text-brand-text" />
            <dd className="min-w-0 truncate text-text-primary">
              <GameName game={row.game} />
            </dd>
          </div>
          <div className="flex min-w-0 items-center gap-2 sm:col-span-2">
            <dt className="sr-only">{tc("organizer")}</dt>
            <Icon name="user" className="size-4 shrink-0 text-brand-text" />
            <dd className="min-w-0 truncate text-text-secondary">{organizerLabel}</dd>
          </div>
        </dl>
      </div>
      <div className="flex min-w-0 flex-col gap-3 border-t border-border p-4 sm:col-span-2 sm:flex-row sm:items-center sm:justify-between lg:col-span-1 lg:flex-col lg:items-stretch lg:justify-center lg:border-s lg:border-t-0">
        <div className="space-y-1.5">
          <RecordStatus item={item} phase={phase} />
          {recordLine(item) ? <p className="text-xs text-text-secondary">{recordLine(item)}</p> : null}
        </div>
        <div className="flex flex-col gap-2 sm:min-w-48 lg:min-w-0">
          <Link href={{ pathname: "/events/[eventId]", params: { eventId: event.id } }} className={buttonClass("secondary", "sm", "w-full")}>
            {tc("details")}
            <span className="sr-only">: {event.title}</span>
          </Link>
          {canLeave ? (
            <button
              type="button"
              className={buttonClass("ghost", "sm", "w-full")}
              onClick={() => {
                leave.clearError();
                setConfirm(true);
              }}
            >
              <Icon name="userMinus" className="size-4" />
              {tp("leave")}
              <span className="sr-only">: {event.title}</span>
            </button>
          ) : null}
          <ActionError error={leave.error} operation="leave" />
        </div>
      </div>

      {confirm ? (
        <ConfirmDialog
          title={tp("leaveTitle")}
          description={tp("leaveDescription")}
          confirmLabel={leave.pending ? tp("leaving") : tp("leaveConfirm")}
          cancelLabel={tp("keep")}
          tone="danger"
          busy={leave.pending}
          onCancel={() => setConfirm(false)}
          onConfirm={async () => {
            const result = await leave.run();
            if (!result.ok && result.skipped) return;
            setConfirm(false);
            if (result.ok) onLeft();
          }}
        />
      ) : null}
    </article>
  );
}

/** Geçmiş, iptal ve tümü: geniş ekranda tablo, mobilde yığılmış liste. */
function HistoryTable({ rows }: { rows: Row[] }) {
  const t = useTranslations("Event.mine");
  const dates = useDates();
  const recordLine = useRecordLine();
  const eventLink = (row: Row) => (
    <Link href={{ pathname: "/events/[eventId]", params: { eventId: row.item.event.id } }} className={cn("rounded-sm font-semibold text-text-primary hover:text-brand-text", focusRing)}>
      {row.item.event.title}
    </Link>
  );
  const thumb = (row: Row) => (
    <EventCover type={row.item.event.type} coverUrl={coverOf(row.game)} emblem="none" className="h-12 w-20 shrink-0 rounded-control border border-border" sizes="5rem" />
  );

  return (
    <>
      <div className={cn(panel, "hidden overflow-x-auto md:block")}>
        <table className="w-full min-w-[44rem] border-collapse text-sm">
          <caption className="sr-only">{t("tableCaption")}</caption>
          <thead>
            <tr className="border-b border-border bg-surface-elevated text-start text-xs font-semibold text-text-secondary">
              <th scope="col" className="px-4 py-3 text-start">{t("column.event")}</th>
              <th scope="col" className="px-4 py-3 text-start">{t("column.date")}</th>
              <th scope="col" className="px-4 py-3 text-start">{t("column.game")}</th>
              <th scope="col" className="px-4 py-3 text-start">{t("column.record")}</th>
              <th scope="col" className="px-4 py-3 text-start">{t("column.status")}</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.item.participationId} className="border-b border-border last:border-b-0">
                <td className="px-4 py-3">
                  <div className="flex min-w-0 items-center gap-3">
                    {thumb(row)}
                    <div className="min-w-0">
                      <div className="line-clamp-2 break-words">{eventLink(row)}</div>
                      <div className="mt-0.5 flex items-center gap-1 text-xs text-text-secondary">
                        <TypeIcon type={row.item.event.type} className="size-3.5" />
                        <TypeName type={row.item.event.type} />
                      </div>
                    </div>
                  </div>
                </td>
                <td className="px-4 py-3 whitespace-nowrap text-text-primary tabular-nums">
                  <time dateTime={row.item.event.startsAt}>{dates.date(row.item.event.startsAt)}</time>
                  <div className="text-xs text-text-secondary">{dates.timeRange(row.item.event.startsAt, row.item.event.endsAt)}</div>
                </td>
                <td className="max-w-40 truncate px-4 py-3 text-text-primary">
                  <GameName game={row.game} />
                </td>
                <td className="px-4 py-3">
                  <RecordStatus item={row.item} phase={row.phase} />
                  {recordLine(row.item) ? <div className="mt-1 text-xs text-text-secondary">{recordLine(row.item)}</div> : null}
                </td>
                <td className="px-4 py-3">
                  <PhaseBadge phase={row.phase} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <ul className="space-y-3 md:hidden">
        {rows.map((row) => (
          <li key={row.item.participationId} className={cn(panel, "space-y-3 p-3")}>
            <div className="flex min-w-0 items-start gap-3">
              {thumb(row)}
              <div className="min-w-0 flex-1">
                <h2 className="text-sm leading-snug break-words">{eventLink(row)}</h2>
                <p className="mt-0.5 text-xs text-text-secondary tabular-nums">
                  <time dateTime={row.item.event.startsAt}>{dates.range(row.item.event.startsAt, row.item.event.endsAt)}</time>
                </p>
                <p className="truncate text-xs text-text-secondary">
                  <GameName game={row.game} />
                </p>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              <PhaseBadge phase={row.phase} />
              <RecordStatus item={row.item} phase={row.phase} />
            </div>
            {recordLine(row.item) ? <p className="text-xs text-text-secondary">{recordLine(row.item)}</p> : null}
          </li>
        ))}
      </ul>
    </>
  );
}

function TypeName({ type }: { type: MyParticipation["event"]["type"] }) {
  const t = useTranslations("Event.type");
  return <>{t(type)}</>;
}
