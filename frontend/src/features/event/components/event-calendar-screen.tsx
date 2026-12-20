"use client";

import { useState, type ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { useGames, useUsers } from "../hooks/use-directory";
import { useEventFilters } from "../hooks/use-filters";
import { useNow } from "../hooks/use-now";
import { useResource } from "../hooks/use-resource";
import { useViewer } from "../hooks/use-viewer";
import { fetchCalendar, type ListQuery } from "../services/event-api";
import { codeOf } from "../services/event-errors";
import { DAYS_PER_WEEK, MONTH_GRID_WEEKS, addDays, dayKey, daysOf, monthGrid, monthKey, parseMonth, parseWeek, phaseOf, startOfWeek } from "../services/event-time";
import type { EventFilters, EventSummary } from "../types/event.types";
import { EventCover, TypeIcon } from "./event-art";
import { EventCardActions, EventStats, coverOf, usePlatformLabels } from "./event-card";
import { EventFiltersBar } from "./event-filters";
import { CreateEventButton, EventTabs } from "./event-frame";
import { EmptyState, ErrorState, LoadingRows, PhaseBadge, RegistrationBadge, SignInRequired, TypeBadge, focusRing, panel, useDates, useUserLabel } from "./event-ui";

const CELL_LIMIT = 2;

/*
 * Ay ve hafta görünümünün ortak görsel dili. Renk anlamı tek yerde: yeşil = izleyicinin bu etkinlikte geçerli kaydı var
 * (`viewerParticipation` ACTIVE/ATTENDED), kırmızı = yok (kayıt olmamış, kaydını iptal etmiş ya da kendi düzenlediği etkinlik).
 * Anlam yalnız renkle verilmez: kayıtlı parçada onay ikonu ve ekran okuyucu metni vardır, lejant iki rengi yazıyla açıklar.
 */
const toneClass = (registered: boolean) =>
  registered ? "border-success/35 border-s-success bg-success/12" : "border-primary/30 border-s-primary bg-primary/10";
const toneHover = (registered: boolean) => (registered ? "hover:bg-success/20" : "hover:bg-primary/20");
const selectedRing = "ring-2 ring-primary ring-offset-1 ring-offset-surface";
/** Ay hücresi ve hafta etkinlik parçası: aynı kart. */
const chipClass = "flex w-full min-w-0 flex-col gap-0.5 rounded-panel border border-s-[3px] px-1.5 py-1 text-start text-xs transition-colors";
/** Gün başlığı şeridi (ay: gün adları, hafta: gün adı ve tarih). */
const headerStrip = "border-b border-border bg-surface-elevated";
const todayTint = "bg-primary/[0.04]";
const selectedDayTint = "bg-surface-elevated";

const dayNumberClass = (today: boolean, muted = false) =>
  cn(
    "flex size-7 shrink-0 items-center justify-center rounded-full font-display text-sm font-bold tabular-nums",
    today ? "bg-primary text-primary-foreground" : muted ? "text-text-secondary" : "text-text-primary"
  );

const dimmed = (phase: ReturnType<typeof phaseOf>) => (phase === "cancelled" || phase === "ended" ? "opacity-70" : null);

/** Parçanın üst satırı: tür ikonu, saat ve (kayıtlıysa) onay ikonu. Ay ve haftada aynıdır. */
function ChipHead({ event, wrap = false, children }: { event: EventSummary; wrap?: boolean; children: ReactNode }) {
  const t = useTranslations("Event.calendar");
  return (
    <span className="flex min-w-0 items-start gap-1 text-[0.6875rem] leading-tight font-semibold text-text-secondary tabular-nums">
      <TypeIcon type={event.type} className="mt-px size-3 shrink-0 text-brand-text" />
      <span className={cn("min-w-0", wrap ? "break-words" : "truncate")}>{children}</span>
      {event.viewerParticipation ? (
        <>
          <Icon name="userCheck" className="ms-auto size-3.5 shrink-0 text-success" />
          <span className="sr-only">{t("registered")}</span>
        </>
      ) : null}
    </span>
  );
}

/** Renk açıklaması: ay ve haftada aynı yerde (takvimin altında), mobil dahil her genişlikte görünür. */
function CalendarLegend({ zone }: { zone: string }) {
  const t = useTranslations("Event.calendar");
  return (
    <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-xs">
      <ul aria-label={t("legendLabel")} className="flex flex-wrap items-center gap-x-4 gap-y-2 font-medium text-text-primary">
        <li className="inline-flex items-center gap-1.5">
          <span aria-hidden="true" className={cn("inline-flex h-4 w-6 items-center justify-end rounded-panel border border-s-[3px] pe-0.5", toneClass(true))}>
            <Icon name="userCheck" className="size-3 text-success" />
          </span>
          {t("legendRegistered")}
        </li>
        <li className="inline-flex items-center gap-1.5">
          <span aria-hidden="true" className={cn("h-4 w-6 rounded-panel border border-s-[3px]", toneClass(false))} />
          {t("legendNotRegistered")}
        </li>
      </ul>
      <p className="text-text-secondary">{t("timezone", { zone })}</p>
    </div>
  );
}

/**
 * Takvim (EVT-07) aylık 42 günlük ızgarayı ya da 7 günlük haftayı tek istekte okur (≤ 62 gün). Sunucu 200'den fazla etkinlikte
 * 422 `CALENDAR_TOO_BUSY` döner ve sonucu kırpmaz; sözleşmenin önerdiği gibi aralık ikiye bölünerek yeniden istenir. Yarılardan
 * biri yine 422 dönerse filtre önerisiyle hata gösterilir. Uzun etkinlik her gününde görünür.
 */
async function loadRange(query: ListQuery & { from: string; to: string }, signal: AbortSignal): Promise<EventSummary[]> {
  try {
    return (await fetchCalendar(query, signal)).items;
  } catch (error) {
    if (codeOf(error) !== "CALENDAR_TOO_BUSY") throw error;
    const middle = new Date((Date.parse(query.from) + Date.parse(query.to)) / 2).toISOString();
    const [first, second] = await Promise.all([fetchCalendar({ ...query, to: middle }, signal), fetchCalendar({ ...query, from: middle }, signal)]);
    const seen = new Set(first.items.map((event) => event.id));
    return [...first.items, ...second.items.filter((event) => !seen.has(event.id))];
  }
}

type Selection = { kind: "event"; id: string } | { kind: "day"; key: string } | null;

/** URL'deki görünüm ve filtrelerden sorgu aralığını kurar. Seçilen gün veya etkinlik yalnız ekran durumunda tutulur. */
export function EventCalendarScreen() {
  const t = useTranslations("Event.calendar");
  const locale = useLocale();
  const viewer = useViewer();
  const now = useNow();
  const { filters, key, params, setFilters } = useEventFilters("/events/calendar");
  const view: "month" | "week" = params.get("view") === "week" ? "week" : "month";
  const { year, month } = parseMonth(params.get("month"));
  const weekStart = parseWeek(params.get("week"));
  const grid = monthGrid(year, month);
  const range = view === "month" ? { from: grid.from, to: grid.to } : { from: weekStart, to: addDays(weekStart, DAYS_PER_WEEK) };
  const rangeKey = view === "month" ? monthKey(year, month) : `week-${dayKey(weekStart)}`;
  const todayKey = dayKey(new Date(now));
  const [selection, setSelection] = useState<Selection>(null);
  const [fresh, setFresh] = useState<Record<string, EventSummary>>({});

  const calendarFilters: EventFilters = { ...filters, q: "", from: "", to: "" };
  const resource = useResource(viewer.status === "authenticated" ? `calendar:${rangeKey}?${key}` : null, (signal) =>
    loadRange({ types: calendarFilters.types, platforms: calendarFilters.platforms, gameId: calendarFilters.gameId, from: range.from.toISOString(), to: range.to.toISOString() }, signal)
  );
  const events = (resource.data ?? []).map((event) => fresh[event.id] ?? event);
  const games = useGames(events.map((event) => event.gameId));
  const users = useUsers(events.map((event) => event.organizerId));

  const byDay = new Map<string, EventSummary[]>();
  for (const event of events) {
    for (const day of daysOf(event, range.from, range.to)) byDay.set(day, [...(byDay.get(day) ?? []), event]);
  }
  const dayEvents = (day: Date) => byDay.get(dayKey(day)) ?? [];

  const location = (): Record<string, string> => (view === "week" ? { view: "week", week: dayKey(weekStart) } : { month: monthKey(year, month) });
  const go = (next: Record<string, string>) => {
    setSelection(null);
    setFilters(filters, next);
  };
  const shift = (offset: number) => {
    if (view === "week") go({ view: "week", week: dayKey(addDays(weekStart, offset * DAYS_PER_WEEK)) });
    else {
      const target = new Date(year, month + offset, 1);
      go({ month: monthKey(target.getFullYear(), target.getMonth()) });
    }
  };
  const isCurrentMonth = monthKey(year, month) === monthKey(new Date(now).getFullYear(), new Date(now).getMonth());
  const isCurrentWeek = dayKey(weekStart) === dayKey(startOfWeek(new Date(now)));
  const atToday = view === "week" ? isCurrentWeek : isCurrentMonth;
  const switchView = (next: "month" | "week") => {
    if (next === view) return;
    if (next === "week") go({ view: "week", week: dayKey(startOfWeek(isCurrentMonth ? new Date(now) : new Date(year, month, 1))) });
    else go({ month: monthKey(weekStart.getFullYear(), weekStart.getMonth()) });
  };

  const rangeLabel =
    view === "month"
      ? new Intl.DateTimeFormat(locale, { month: "long", year: "numeric" }).format(new Date(year, month, 1))
      : new Intl.DateTimeFormat(locale, { day: "numeric", month: "long", year: "numeric" }).formatRange(weekStart, addDays(weekStart, DAYS_PER_WEEK - 1));
  const dayLabel = (day: Date) => new Intl.DateTimeFormat(locale, { weekday: "long", day: "numeric", month: "long" }).format(day);
  const rangeDays = view === "month" ? grid.days.filter((day) => day.getMonth() === month) : Array.from({ length: DAYS_PER_WEEK }, (_, index) => addDays(weekStart, index));
  const agendaDays = rangeDays.filter((day) => byDay.has(dayKey(day)));
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  const selectedEvent = selection?.kind === "event" ? events.find((event) => event.id === selection.id) : undefined;
  const select = (id: string) => setSelection(selection?.kind === "event" && selection.id === id ? null : { kind: "event", id });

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
          <EventFiltersBar filters={calendarFilters} onChange={(next) => setFilters(next, location())} mode="calendar" action={<CreateEventButton />} />

          <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
            <div className="flex min-w-0 flex-wrap items-center gap-2">
              <button type="button" className={buttonClass("secondary", "sm", "w-9 px-0")} onClick={() => shift(-1)} aria-label={view === "week" ? t("previousWeek") : t("previous")}>
                <Icon name="chevron" className="size-4 rotate-90" />
              </button>
              <button type="button" className={buttonClass("secondary", "sm", "w-9 px-0")} onClick={() => shift(1)} aria-label={view === "week" ? t("nextWeek") : t("next")}>
                <Icon name="chevron" className="size-4 -rotate-90" />
              </button>
              <h2 className="mx-1 font-display text-xl font-semibold text-text-primary capitalize sm:text-2xl" aria-live="polite">
                {rangeLabel}
              </h2>
              <button type="button" className={buttonClass("ghost", "sm")} onClick={() => go(view === "week" ? { view: "week" } : {})} disabled={atToday}>
                {view === "week" ? t("thisWeek") : t("thisMonth")}
              </button>
            </div>
            <div role="group" aria-label={t("viewLabel")} className="inline-flex rounded-control border border-border bg-surface p-1">
              {(["month", "week"] as const).map((value) => (
                <button
                  key={value}
                  type="button"
                  aria-pressed={view === value}
                  onClick={() => switchView(value)}
                  className={cn(
                    "inline-flex h-8 items-center gap-1.5 rounded-sm px-3 text-sm font-semibold transition-colors",
                    view === value ? "bg-primary text-primary-foreground" : "text-text-secondary hover:bg-surface-elevated hover:text-text-primary",
                    focusRing
                  )}
                >
                  <Icon name={value === "month" ? "calendar" : "clock"} className="size-4" />
                  {t(`view.${value}`)}
                </button>
              ))}
            </div>
          </div>

          {resource.error ? (
            codeOf(resource.error) === "CALENDAR_TOO_BUSY" ? (
              <EmptyState icon="filter" title={t("tooBusyTitle")} description={t("tooBusyDescription")} />
            ) : (
              <ErrorState error={resource.error} retry={resource.reload} operation="calendar" />
            )
          ) : (
            <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_21rem] xl:items-start">
              <div className="min-w-0">
                {view === "month" ? (
                  <MonthGrid
                    days={grid.days}
                    month={month}
                    monthLabel={rangeLabel}
                    todayKey={todayKey}
                    now={now}
                    loading={resource.loading}
                    dayEvents={dayEvents}
                    selection={selection}
                    onSelectDay={(keyOfDay) => setSelection(selection?.kind === "day" && selection.key === keyOfDay ? null : { kind: "day", key: keyOfDay })}
                    onSelectEvent={select}
                  />
                ) : (
                  <WeekGrid
                    weekStart={weekStart}
                    weekLabel={rangeLabel}
                    todayKey={todayKey}
                    now={now}
                    loading={resource.loading}
                    dayEvents={dayEvents}
                    selection={selection}
                    onSelectDay={(keyOfDay) => setSelection(selection?.kind === "day" && selection.key === keyOfDay ? null : { kind: "day", key: keyOfDay })}
                    onSelectEvent={select}
                  />
                )}
                {/* Mobil: ızgara yerine gün gün liste (yalnız etkinliği olan günler); kartlarda Katıl ve Detaylar vardır. */}
                <div className="space-y-6 md:hidden">
                  {resource.loading ? (
                    <LoadingRows count={3} />
                  ) : (
                    agendaDays.map((day) => (
                      <section key={dayKey(day)} aria-labelledby={`day-${dayKey(day)}`}>
                        <h3 id={`day-${dayKey(day)}`} className="mb-2 flex items-center gap-2 font-display text-base font-semibold text-text-primary capitalize">
                          {dayLabel(day)}
                          {dayKey(day) === todayKey ? <span className="text-xs font-semibold text-brand-text normal-case">{t("today")}</span> : null}
                        </h3>
                        <ul className="space-y-2">
                          {dayEvents(day).map((event) => (
                            <li key={event.id}>
                              <AgendaItem
                                event={event}
                                day={day}
                                now={now}
                                viewerId={viewer.accountId}
                                onJoined={(next) => (next ? setFresh((previous) => ({ ...previous, [next.id]: next })) : resource.reload())}
                              />
                            </li>
                          ))}
                        </ul>
                      </section>
                    ))
                  )}
                </div>

                {!resource.loading && events.length === 0 ? (
                  <div className="mt-6 md:hidden">
                    <EmptyState icon="calendar" title={view === "week" ? t("emptyWeekTitle") : t("emptyTitle")} description={t("emptyDescription")} />
                  </div>
                ) : null}

                <CalendarLegend zone={zone} />
              </div>

              <aside aria-label={t("panelLabel")} className="hidden min-w-0 md:block xl:sticky xl:top-24">
                {selectedEvent ? (
                  <SelectedEvent
                    event={selectedEvent}
                    now={now}
                    viewerId={viewer.accountId}
                    game={selectedEvent.gameId ? games(selectedEvent.gameId) : null}
                    organizer={users(selectedEvent.organizerId)}
                    onClose={() => setSelection(null)}
                    onJoined={(next) => (next ? setFresh((previous) => ({ ...previous, [next.id]: next })) : resource.reload())}
                  />
                ) : (
                  <AgendaPanel
                    title={selection?.kind === "day" ? dayLabel(rangeDays.find((day) => dayKey(day) === selection.key) ?? grid.days.find((day) => dayKey(day) === selection.key) ?? new Date()) : view === "week" ? t("weekEvents") : t("monthEvents")}
                    events={
                      selection?.kind === "day"
                        ? byDay.get(selection.key) ?? []
                        : [...new Map(rangeDays.flatMap((day) => dayEvents(day)).map((event) => [event.id, event])).values()].sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))
                    }
                    loading={resource.loading}
                    empty={selection?.kind === "day" ? t("dayEmptyShort") : view === "week" ? t("emptyWeekTitle") : t("emptyTitle")}
                    onSelect={select}
                    onClear={selection?.kind === "day" ? () => setSelection(null) : undefined}
                  />
                )}
              </aside>
            </div>
          )}
        </>
      )}
    </>
  );
}

/* ---------------------------------- Ay ---------------------------------- */

function MonthGrid({
  days,
  month,
  monthLabel,
  todayKey,
  now,
  loading,
  dayEvents,
  selection,
  onSelectDay,
  onSelectEvent
}: {
  days: Date[];
  month: number;
  monthLabel: string;
  todayKey: string;
  now: number;
  loading: boolean;
  dayEvents: (day: Date) => EventSummary[];
  selection: Selection;
  onSelectDay: (key: string) => void;
  onSelectEvent: (id: string) => void;
}) {
  const t = useTranslations("Event.calendar");
  const locale = useLocale();
  const dates = useDates();
  const weekdays = days.slice(0, DAYS_PER_WEEK).map((day) => ({
    short: new Intl.DateTimeFormat(locale, { weekday: "short" }).format(day),
    long: new Intl.DateTimeFormat(locale, { weekday: "long" }).format(day)
  }));
  const dayLabel = (day: Date) => new Intl.DateTimeFormat(locale, { weekday: "long", day: "numeric", month: "long" }).format(day);

  return (
    <div className={cn(panel, "hidden overflow-hidden md:block", loading && "motion-safe:animate-pulse")} aria-busy={loading}>
      <table className="w-full table-fixed border-collapse">
        <caption className="sr-only">{t("gridCaption", { month: monthLabel })}</caption>
        <thead>
          <tr>
            {weekdays.map((weekday) => (
              <th key={weekday.long} scope="col" className={cn(headerStrip, "border-e px-2 py-2.5 text-start text-xs font-semibold text-text-secondary last:border-e-0")}>
                <abbr title={weekday.long} className="no-underline">{weekday.short}</abbr>
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {Array.from({ length: MONTH_GRID_WEEKS }, (_, week) => (
            <tr key={week}>
              {days.slice(week * DAYS_PER_WEEK, (week + 1) * DAYS_PER_WEEK).map((day) => {
                const keyOfDay = dayKey(day);
                const items = dayEvents(day);
                const outside = day.getMonth() !== month;
                const daySelected = selection?.kind === "day" && selection.key === keyOfDay;
                return (
                  <td
                    key={keyOfDay}
                    className={cn(
                      "h-28 border-e border-b border-border align-top last:border-e-0 lg:h-32",
                      outside && "bg-background/50",
                      keyOfDay === todayKey && todayTint,
                      daySelected && selectedDayTint
                    )}
                  >
                    <div className="flex h-full flex-col gap-1 p-1.5">
                      <button
                        type="button"
                        aria-pressed={daySelected}
                        aria-label={t("dayButton", { day: dayLabel(day), count: items.length })}
                        onClick={() => onSelectDay(keyOfDay)}
                        className={cn(dayNumberClass(keyOfDay === todayKey, outside), "self-start", keyOfDay === todayKey ? null : "hover:bg-surface", focusRing)}
                      >
                        {day.getDate()}
                      </button>
                      {items.slice(0, CELL_LIMIT).map((event) => {
                        // Önceki günde başlayıp bu güne taşan etkinlikte başlangıç saati yanıltıcıdır: "devam" yazılır.
                        const continues = dayKey(new Date(event.startsAt)) !== keyOfDay;
                        const selected = selection?.kind === "event" && selection.id === event.id;
                        const phase = phaseOf(event, now);
                        const registered = event.viewerParticipation !== null;
                        return (
                          <button
                            key={event.id}
                            type="button"
                            aria-pressed={selected}
                            onClick={() => onSelectEvent(event.id)}
                            title={`${event.title} · ${dates.range(event.startsAt, event.endsAt)}`}
                            className={cn(chipClass, toneClass(registered), toneHover(registered), dimmed(phase), selected && selectedRing, focusRing)}
                          >
                            <ChipHead event={event}>{continues ? t("continues") : dates.time(event.startsAt)}</ChipHead>
                            <span className={cn("w-full truncate leading-snug font-semibold text-text-primary", phase === "cancelled" && "line-through")}>{event.title}</span>
                          </button>
                        );
                      })}
                      {items.length > CELL_LIMIT ? (
                        <button type="button" onClick={() => onSelectDay(keyOfDay)} className={cn("self-start rounded-sm px-1 text-xs font-semibold text-brand-text hover:underline", focusRing)}>
                          {t("more", { count: items.length - CELL_LIMIT })}
                        </button>
                      ) : null}
                    </div>
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/* --------------------------------- Hafta --------------------------------- */

/** "3:00 PM" gibi saat metni kendi içinde bölünmesin; satır yalnız aralığın tiresinden sonra kırılabilir. */
const unbroken = (value: string) => value.replace(/\s/g, "\u00a0");

/**
 * Haftalık görünüm: ay ızgarasının tek haftalık karşılığı. Saat sütunu ve saat satırları yoktur; yedi eşit gün kutusu, ay
 * görünümüyle aynı başlık, gün numarası, kart ve renkleri kullanır. Fark yalnız kartın saat metnidir: tek günlük etkinlikte
 * "başlangıç–bitiş"; birden çok güne yayılan etkinlik her gününde ayrı karttır (ilk gün "Başlangıç", aradaki günler "Tüm gün",
 * son gün "Bitiş" saati). Kartlar gün içinde başlangıç saatine göre alt alta dizilir; kart sayısı sınırlanmaz.
 */
function WeekGrid({
  weekStart,
  weekLabel,
  todayKey,
  now,
  loading,
  dayEvents,
  selection,
  onSelectDay,
  onSelectEvent
}: {
  weekStart: Date;
  weekLabel: string;
  todayKey: string;
  now: number;
  loading: boolean;
  dayEvents: (day: Date) => EventSummary[];
  selection: Selection;
  onSelectDay: (key: string) => void;
  onSelectEvent: (id: string) => void;
}) {
  const t = useTranslations("Event.calendar");
  const locale = useLocale();
  const dates = useDates();
  const days = Array.from({ length: DAYS_PER_WEEK }, (_, index) => addDays(weekStart, index));
  const dayLabel = (day: Date) => new Intl.DateTimeFormat(locale, { weekday: "long", day: "numeric", month: "long" }).format(day);
  const byStart = (a: EventSummary, b: EventSummary) => Date.parse(a.startsAt) - Date.parse(b.startsAt) || Date.parse(a.endsAt) - Date.parse(b.endsAt);
  /** Kartın saat metni; bitiş anı dışlanır (gece yarısında biten etkinlik ertesi güne geçmez, `daysOf` ile aynı kural). */
  const timeOn = (event: EventSummary, keyOfDay: string) => {
    const startsBefore = dayKey(new Date(event.startsAt)) < keyOfDay;
    const endsAfter = dayKey(new Date(Date.parse(event.endsAt) - 1)) > keyOfDay;
    if (startsBefore && endsAfter) return t("allDay");
    if (startsBefore) return t("endsAt", { time: dates.time(event.endsAt) });
    if (endsAfter) return t("startsAt", { time: dates.time(event.startsAt) });
    return `${unbroken(dates.time(event.startsAt))}–\u200b${unbroken(dates.time(event.endsAt))}`;
  };

  return (
    <div className={cn(panel, "hidden overflow-hidden md:block", loading && "motion-safe:animate-pulse")} aria-busy={loading}>
      <table className="w-full table-fixed border-collapse">
        <caption className="sr-only">{t("weekCaption", { range: weekLabel })}</caption>
        <thead>
          <tr>
            {days.map((day) => (
              <th key={dayKey(day)} scope="col" className={cn(headerStrip, "border-e px-2 py-2.5 text-start text-xs font-semibold text-text-secondary last:border-e-0")}>
                <abbr title={new Intl.DateTimeFormat(locale, { weekday: "long" }).format(day)} className="no-underline">
                  {new Intl.DateTimeFormat(locale, { weekday: "short" }).format(day)}
                </abbr>
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          <tr>
            {days.map((day) => {
              const keyOfDay = dayKey(day);
              const items = [...dayEvents(day)].sort(byStart);
              const today = keyOfDay === todayKey;
              const daySelected = selection?.kind === "day" && selection.key === keyOfDay;
              return (
                <td key={keyOfDay} className={cn("h-64 border-e border-border align-top last:border-e-0", today && todayTint, daySelected && selectedDayTint)}>
                  <div className="flex h-full flex-col gap-1 p-1.5">
                    <button
                      type="button"
                      aria-pressed={daySelected}
                      aria-label={t("dayButton", { day: dayLabel(day), count: items.length })}
                      onClick={() => onSelectDay(keyOfDay)}
                      className={cn(dayNumberClass(today), "self-start", today ? null : "hover:bg-surface", focusRing)}
                    >
                      {day.getDate()}
                    </button>
                    {items.map((event) => {
                      const selected = selection?.kind === "event" && selection.id === event.id;
                      const phase = phaseOf(event, now);
                      const registered = event.viewerParticipation !== null;
                      return (
                        <button
                          key={event.id}
                          type="button"
                          aria-pressed={selected}
                          onClick={() => onSelectEvent(event.id)}
                          title={`${event.title} · ${dates.range(event.startsAt, event.endsAt)}`}
                          className={cn(chipClass, toneClass(registered), toneHover(registered), dimmed(phase), selected && selectedRing, focusRing)}
                        >
                          <span className="sr-only">{dayLabel(day)}, </span>
                          <ChipHead event={event} wrap>
                            {timeOn(event, keyOfDay)}
                          </ChipHead>
                          <span className={cn("line-clamp-3 leading-snug font-semibold break-words text-text-primary", phase === "cancelled" && "line-through")}>{event.title}</span>
                        </button>
                      );
                    })}
                  </div>
                </td>
              );
            })}
          </tr>
        </tbody>
      </table>
    </div>
  );
}

/* --------------------------------- Panel --------------------------------- */

/** Mobil ajanda satırı: saat, tür, durum, başlık ve Katıl/Detaylar. Çok günlü etkinlik sonraki günlerde "devam" yazar. */
function AgendaItem({ event, day, now, viewerId, onJoined }: { event: EventSummary; day: Date; now: number; viewerId: string | null; onJoined: (next: EventSummary | null) => void }) {
  const t = useTranslations("Event.calendar");
  const dates = useDates();
  const phase = phaseOf(event, now);
  const continues = dayKey(new Date(event.startsAt)) !== dayKey(day);
  return (
    <article className={cn(panel, "space-y-2.5 border-s-[3px] p-3", event.viewerParticipation ? "border-s-success" : "border-s-primary")}>
      <div className="flex flex-wrap items-center gap-1.5">
        <span className="me-1 inline-flex items-center gap-1 text-sm font-semibold text-text-primary tabular-nums">
          <Icon name="clock" className="size-4 text-brand-text" />
          {continues ? t("continues") : dates.timeRange(event.startsAt, event.endsAt)}
        </span>
        <TypeBadge type={event.type} />
        <PhaseBadge phase={phase} />
        <RegistrationBadge status={event.viewerParticipation} phase={phase} />
      </div>
      <h4 className="font-display text-base leading-snug font-semibold break-words text-text-primary">{event.title}</h4>
      <EventCardActions event={event} phase={phase} viewerId={viewerId} onJoined={onJoined} />
    </article>
  );
}

/** Seçilen aralığın etkinliklerini gösterir. Yükleme sürerken boş sonuç mesajını bekletir. */
function AgendaPanel({ title, events, loading, empty, onSelect, onClear }: { title: string; events: EventSummary[]; loading: boolean; empty: string; onSelect: (id: string) => void; onClear?: () => void }) {
  const t = useTranslations("Event.calendar");
  const locale = useLocale();
  const dates = useDates();
  return (
    <section aria-labelledby="calendar-agenda" className={cn(panel, "p-4")}>
      <div className="mb-3 flex items-start justify-between gap-2">
        <h2 id="calendar-agenda" className="font-display text-base font-semibold text-text-primary first-letter:uppercase">{title}</h2>
        {onClear ? (
          <button type="button" className={buttonClass("ghost", "sm", "-me-2 -mt-1 w-9 px-0")} onClick={onClear} aria-label={t("clearSelection")}>
            <Icon name="close" className="size-4" />
          </button>
        ) : null}
      </div>
      {loading ? (
        <LoadingRows count={2} />
      ) : events.length === 0 ? (
        <p className="text-sm text-text-secondary">{empty}</p>
      ) : (
        <>
          <p className="mb-3 text-xs text-text-secondary">{t("panelHint")}</p>
          <ul className="space-y-2">
            {events.map((event) => {
              const start = new Date(event.startsAt);
              return (
                <li key={event.id}>
                  <button type="button" onClick={() => onSelect(event.id)} className={cn("flex w-full items-center gap-3 rounded-xl border border-border bg-surface-elevated p-2 text-start transition-colors hover:border-primary/60", focusRing)}>
                    <span className="flex w-11 shrink-0 flex-col items-center rounded-panel border border-border bg-surface py-1">
                      <span className="text-[0.625rem] font-semibold text-brand-text uppercase">{new Intl.DateTimeFormat(locale, { month: "short" }).format(start)}</span>
                      <span className="font-display text-lg leading-none font-bold text-text-primary tabular-nums">{start.getDate()}</span>
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-semibold text-text-primary">{event.title}</span>
                      <span className="flex items-center gap-1.5 text-xs text-text-secondary">
                        <TypeIcon type={event.type} className="size-3.5 shrink-0" />
                        <span className="truncate tabular-nums">{dates.timeRange(event.startsAt, event.endsAt)}</span>
                      </span>
                    </span>
                    {event.viewerParticipation ? <Icon name="userCheck" className="size-4 shrink-0 text-success" aria-label={t("registered")} /> : null}
                  </button>
                </li>
              );
            })}
          </ul>
        </>
      )}
    </section>
  );
}

/** Takvimde seçilen etkinliği izleyicinin katılım işlemleriyle birlikte gösterir. */
function SelectedEvent({
  event,
  now,
  viewerId,
  game,
  organizer,
  onClose,
  onJoined
}: {
  event: EventSummary;
  now: number;
  viewerId: string | null;
  game: ReturnType<ReturnType<typeof useGames>> | null;
  organizer: ReturnType<ReturnType<typeof useUsers>>;
  onClose: () => void;
  onJoined: (next: EventSummary | null) => void;
}) {
  const t = useTranslations("Event.calendar");
  const tCard = useTranslations("Event.card");
  const platforms = usePlatformLabels();
  const organizerLabel = useUserLabel()(organizer);
  const phase = phaseOf(event, now);
  return (
    <section aria-labelledby="calendar-selected" className={cn(panel, "overflow-hidden")}>
      <EventCover type={event.type} coverUrl={coverOf(game)} className="aspect-[16/8] border-b border-border" sizes="21rem">
        <div className="absolute inset-x-0 top-0 flex items-start justify-between gap-2 p-3">
          <TypeBadge type={event.type} solid />
          <button type="button" onClick={onClose} className={buttonClass("secondary", "sm", "w-9 bg-surface px-0")} aria-label={t("clearSelection")}>
            <Icon name="close" className="size-4" />
          </button>
        </div>
      </EventCover>
      <div className="space-y-3 p-4">
        <div className="flex flex-wrap gap-1.5">
          <PhaseBadge phase={phase} />
          <RegistrationBadge status={event.viewerParticipation} phase={phase} />
        </div>
        <h2 id="calendar-selected" className="font-display text-lg leading-snug font-semibold break-words text-text-primary">{event.title}</h2>
        <EventStats startsAt={event.startsAt} endsAt={event.endsAt} participantCount={event.participantCount} capacity={event.capacity} remainingCapacity={event.remainingCapacity} open={phase === "upcoming" || phase === "ongoing"} />
        <dl className="space-y-1.5 text-sm text-text-secondary">
          {event.gameId ? (
            <div className="flex min-w-0 items-center gap-2">
              <dt className="sr-only">{tCard("game")}</dt>
              <Icon name="gamepad" className="size-4 shrink-0" />
              <dd className="truncate font-medium text-text-primary">{game?.state === "found" ? game.value.title : tCard("gameLoading")}</dd>
            </div>
          ) : null}
          {event.platforms.length > 0 ? (
            <div className="flex min-w-0 items-center gap-2">
              <dt className="sr-only">{tCard("platforms")}</dt>
              <Icon name="desktop" className="size-4 shrink-0" />
              <dd className="truncate">{platforms(event.platforms)}</dd>
            </div>
          ) : null}
          <div className="flex min-w-0 items-center gap-2">
            <dt className="sr-only">{tCard("organizer")}</dt>
            <Icon name="user" className="size-4 shrink-0" />
            <dd className="truncate">{organizerLabel}</dd>
          </div>
        </dl>
        <EventCardActions event={event} phase={phase} viewerId={viewerId} onJoined={onJoined} />
      </div>
    </section>
  );
}
