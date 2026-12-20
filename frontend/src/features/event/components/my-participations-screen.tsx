"use client";

import { useId, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Select } from "@/shared/components/ui/select";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useGames, useUsers, type Lookup } from "../hooks/use-directory";
import { useNow } from "../hooks/use-now";
import { usePaged } from "../hooks/use-paged";
import { useViewer } from "../hooks/use-viewer";
import { fetchMyParticipations, leaveEvent } from "../services/event-api";
import { canLeaveEvent, phaseOf, type EventPhase } from "../services/event-time";
import type { GameCard, HistoryState, MyParticipation, UserCard } from "../types/event.types";
import { EventCover } from "./event-art";
import { coverOf } from "./event-card";
import { CreateEventButton, EventTabs } from "./event-frame";
import { ActionError, Chip, EmptyState, ErrorState, LoadMore, LoadingRows, PhaseBadge, SignInRequired, SuccessNote, TypeBadge, focusRing, panel, useDates, useUserLabel } from "./event-ui";

/** Açılır listedeki sıra; varsayılan (URL'de `state` yokken) Tümü'dür. */
const STATES: readonly HistoryState[] = ["ALL", "UPCOMING", "COMPLETED", "CANCELLED"];

/** URL'deki tanımsız geçmiş filtresini tüm kayıtlar seçimine döndürür. */
function parseState(value: string | null): HistoryState {
  return STATES.includes(value as HistoryState) ? (value as HistoryState) : "ALL";
}

type Row = { item: MyParticipation; phase: EventPhase; game: Lookup<GameCard> | null; organizer: Lookup<UserCard> };

/**
 * Katılım geçmişi (EVT-23): yalnız kendi kayıtların. `status` kayıt durumudur, doğrulanmış fiilî katılım değildir ("Kayıtlıydın").
 * Ayrılıp yeniden kaydolan kullanıcıda aynı etkinlik birden çok kayıtla görünür. Durum tek açılır listeden seçilir (varsayılan
 * Tümü). Geçerli kayıttan kart üzerinden ayrılmak mümkündür. Hatırlatmaları sunucu planlar. Bu ekran bildirim tercihlerini yönetmez.
 */
export function MyParticipationsScreen() {
  const t = useTranslations("Event.mine");
  const viewer = useViewer();
  const now = useNow();
  const params = useSearchParams();
  const router = useRouter();
  const filterId = useId();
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
      <h1 className="sr-only">{t("title")}</h1>
      <EventTabs />
      {viewer.status === "loading" ? (
        <LoadingRows />
      ) : viewer.status === "guest" ? (
        <SignInRequired />
      ) : (
        <>
          <div className={cn(panel, "mb-6 flex flex-wrap items-end justify-between gap-3 p-4 sm:p-5")}>
            <div className="flex w-full min-w-0 flex-col gap-1.5 sm:w-64">
              <label htmlFor={filterId} className="text-sm font-medium text-text-primary">
                {t("filterLabel")}
              </label>
              <Select
                id={filterId}
                value={state}
                onChange={(value) => {
                  setLeft(false);
                  router.replace({ pathname: "/events/mine", query: value === "ALL" ? {} : { state: value } }, { scroll: false });
                }}
                options={STATES.map((value) => ({ value, label: t(`state.${value}`) }))}
              />
            </div>
            <div className="flex shrink-0 items-end max-sm:w-full max-sm:[&>*]:w-full">
              <CreateEventButton />
            </div>
          </div>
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
              <ul className="space-y-4">
                {rows.map((row) => (
                  <li key={row.item.participationId}>
                    <ParticipationCard
                      row={row}
                      onLeft={() => {
                        setLeft(true);
                        list.reload();
                      }}
                    />
                  </li>
                ))}
              </ul>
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

/** Katılım durumuna göre kayıt veya iptal zamanını yerel metinle gösterir. */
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

/** Oyuna bağlanmamış etkinliği kartı henüz çözülemeyen oyundan ayırır. */
function GameName({ game }: { game: Lookup<GameCard> | null }) {
  const t = useTranslations("Event.card");
  const tDetail = useTranslations("Event.detail");
  if (!game) return <span className="text-text-secondary">{tDetail("noGame")}</span>;
  if (game.state === "found") return <>{game.value.title}</>;
  return <span className="text-text-secondary">{game.state === "loading" ? t("gameLoading") : t("gameUnknown")}</span>;
}

/** Katılım kaydı kartı (tüm durumlarda aynı): solda kapak, ortada bilgiler, sağda kayıt durumu ve ayrılma. */
function ParticipationCard({ row, onLeft }: { row: Row; onLeft: () => void }) {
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
  const canLeave = canLeaveEvent(item.status, phase);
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
