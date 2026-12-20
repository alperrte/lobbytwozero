"use client";

import { useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { cn } from "@/shared/utils/cn";
import { useGames, useUsers } from "../hooks/use-directory";
import { useEventFilters } from "../hooks/use-filters";
import { useNow } from "../hooks/use-now";
import { usePaged } from "../hooks/use-paged";
import { useViewer } from "../hooks/use-viewer";
import { listEvents } from "../services/event-api";
import { EMPTY_FILTERS, hasActiveFilters } from "../services/event-query";
import { dayRangeToIso, phaseOf } from "../services/event-time";
import type { EventSummary } from "../types/event.types";
import { EventCard, EventCardActions } from "./event-card";
import { EventFiltersBar } from "./event-filters";
import { CreateEventButton, EventTabs } from "./event-frame";
import { EmptyState, ErrorState, LoadMore, SignInRequired, panel } from "./event-ui";

const PAGE_SIZE = 20;

/**
 * Etkinlikler ana ekranı (EVT-04/05/06): filtreler ve süren/yaklaşan etkinlik kartları. Sunucu yalnız bitmemiş ve iptal
 * edilmemiş etkinlikleri döndürür; sıra sabittir (başlangıç artan). Öne çıkarma mekanizması yoktur: kartlar eşit ağırlıktadır.
 * Oyun ve düzenleyici adları görünen sayfa için TOPLU çözülür. Karttan katılımdan sonra etkinlik sunucudan yeniden okunur.
 */
export function EventsHomeScreen() {
  const t = useTranslations("Event.home");
  const viewer = useViewer();
  const now = useNow();
  const { filters, key, setFilters } = useEventFilters("/events");
  const list = usePaged<EventSummary>(viewer.status === "authenticated" ? `events?${key}` : null, (event) => event.id, (page, signal) =>
    listEvents({ ...filters, types: filters.types, platforms: filters.platforms, ...dayRangeToIso(filters.from, filters.to), page, size: PAGE_SIZE }, signal)
  );
  const [fresh, setFresh] = useState<Record<string, EventSummary>>({});
  const items = list.items.map((event) => fresh[event.id] ?? event);
  const games = useGames(items.map((event) => event.gameId));
  const users = useUsers(items.map((event) => event.organizerId));
  const filtered = hasActiveFilters(filters);

  const ongoing = items.filter((event) => phaseOf(event, now) === "ongoing");
  const upcoming = items.filter((event) => phaseOf(event, now) === "upcoming");

  const renderGrid = (events: EventSummary[]) => (
    <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
      {events.map((event) => (
        <li key={event.id}>
          <EventCard
            event={event}
            now={now}
            viewerId={viewer.accountId}
            game={event.gameId ? games(event.gameId) : null}
            organizer={users(event.organizerId)}
            actions={
              <EventCardActions
                event={event}
                phase={phaseOf(event, now)}
                viewerId={viewer.accountId}
                onJoined={(next) => {
                  if (next) setFresh((previous) => ({ ...previous, [next.id]: next }));
                  else list.reload();
                }}
              />
            }
          />
        </li>
      ))}
    </ul>
  );

  return (
    <>
      <h1 className="sr-only">{t("title")}</h1>
      <EventTabs />
      {viewer.status === "loading" ? (
        <CardsSkeleton />
      ) : viewer.status === "guest" ? (
        <SignInRequired />
      ) : (
        <>
          <EventFiltersBar filters={filters} onChange={setFilters} action={<CreateEventButton />} />
          {list.loading ? (
            <CardsSkeleton />
          ) : list.error ? (
            <ErrorState error={list.error} retry={list.reload} operation="list" />
          ) : items.length === 0 ? (
            filtered ? (
              <EmptyState icon="filter" title={t("emptyFilteredTitle")} description={t("emptyFilteredDescription")}>
                <button type="button" className={buttonClass("secondary")} onClick={() => setFilters(EMPTY_FILTERS)}>
                  {t("clearFilters")}
                </button>
              </EmptyState>
            ) : (
              <EmptyState title={t("emptyTitle")} description={t("emptyDescription")} />
            )
          ) : (
            <div className="space-y-10">
              {ongoing.length > 0 ? (
                <Section id="events-ongoing" title={t("ongoing")} count={ongoing.length} live>
                  {renderGrid(ongoing)}
                </Section>
              ) : null}
              {upcoming.length > 0 ? (
                <Section id="events-upcoming" title={t("upcoming")} count={upcoming.length} total={t("resultCount", { count: list.totalItems })}>
                  {renderGrid(upcoming)}
                </Section>
              ) : null}
              <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
            </div>
          )}
        </>
      )}
    </>
  );
}

/** Aynı kart düzenini devam eden ve yaklaşan etkinlikler için kullanır. */
function Section({ id, title, count, total, live = false, children }: { id: string; title: string; count: number; total?: string; live?: boolean; children: ReactNode }) {
  const t = useTranslations("Event.home");
  return (
    <section aria-labelledby={id}>
      <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <h2 id={id} className="flex items-center gap-3 font-display text-2xl font-bold text-text-primary">
          {live ? <span aria-hidden="true" className="size-2.5 rounded-full bg-primary ring-4 ring-primary/20" /> : <span aria-hidden="true" className="h-6 w-1 bg-primary" />}
          {title}
          <span className="text-base font-semibold text-text-secondary tabular-nums">{t("sectionCount", { count })}</span>
        </h2>
        {total ? (
          <p role="status" className="sr-only">
            {total}
          </p>
        ) : null}
      </div>
      {children}
    </section>
  );
}

/** İlk sonuçlar beklenirken kartların yerini ayırır. */
function CardsSkeleton() {
  const t = useTranslations("Event.state");
  return (
    <div role="status" className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
      <span className="sr-only">{t("loading")}</span>
      {Array.from({ length: 3 }, (_, index) => (
        <div key={index} aria-hidden="true" className={cn(panel, "overflow-hidden motion-safe:animate-pulse")}>
          <div className="aspect-[16/8] bg-surface-elevated" />
          <div className="space-y-3 p-4">
            <div className="h-5 w-2/3 rounded-control bg-surface-elevated" />
            <div className="h-10 rounded-control bg-surface-elevated" />
            <div className="h-10 rounded-control bg-surface-elevated" />
          </div>
        </div>
      ))}
    </div>
  );
}
