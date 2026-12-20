"use client";

import { memo, useId, useRef, useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { MultiSelect } from "@/shared/components/ui/multi-select";
import { ovalControlClass, ovalControlSize } from "@/shared/components/ui/styles";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useDateLabels } from "../hooks/use-date-labels";
import { useGames } from "../hooks/use-directory";
import { useNow } from "../hooks/use-now";
import { useResource } from "../hooks/use-resource";
import { useViewer } from "../hooks/use-viewer";
import {
  CAPACITY_MAX,
  INPUT_OVERFLOW_ALLOWANCE,
  DESCRIPTION_MAX,
  TITLE_MAX,
  constrainEnd,
  emptyDraft,
  toWriteBody,
  validateDraft,
  type EventDraft,
  type EventField,
  type EventIssue
} from "../schemas/event-form";
import { createEvent, fetchEvent, updateEvent } from "../services/event-api";
import { codeOf, invalidFieldsOf, statusOf } from "../services/event-errors";
import { dayKey, isoToLocal, localToIso, phaseOf } from "../services/event-time";
import { EVENT_PLATFORMS, EVENT_TYPES, type EventDetail, type EventPlatform, type EventType } from "../types/event.types";
import { EventCover, TypeIcon } from "./event-art";
import { EventDateTimeField } from "./event-date-time-field";
import { EventStats, coverOf, usePlatformLabels } from "./event-card";
import { EventHeading } from "./event-frame";
import { ActionError, Chip, Counter, EmptyState, ErrorState, FieldError, SignInRequired, TypeBadge, inputClass, labelClass, panel } from "./event-ui";
import { GamePicker } from "./game-picker";

const FIELD_ORDER: readonly EventField[] = ["type", "title", "description", "startsAt", "endsAt", "capacity"];

/** Düzenleme için sunucunun UTC zamanlarını yerel forma, isteğe bağlı alanları giriş değerlerine dönüştürür. */
function draftFrom(event: EventDetail): EventDraft {
  return {
    type: event.type,
    title: event.title,
    description: event.description,
    startsAt: isoToLocal(event.startsAt),
    endsAt: isoToLocal(event.endsAt),
    gameId: event.gameId ?? "",
    platforms: event.platforms,
    capacity: event.capacity === null ? "" : String(event.capacity)
  };
}

/** Oluşturma (EVT-01) ve düzenleme (EVT-14) ekranı. Düzenleme yalnız düzenleyiciye ve etkinlik başlamadan açılır. */
export function EventFormScreen({ mode, eventId }: { mode: "create" | "edit"; eventId?: string }) {
  const t = useTranslations("Event.form");
  const tState = useTranslations("Event.state");
  const viewer = useViewer();
  const now = useNow();
  const resource = useResource(mode === "edit" && eventId && viewer.status === "authenticated" ? `edit:${eventId}` : null, (signal) => fetchEvent(eventId as string, signal));
  const title = mode === "create" ? t("createTitle") : t("editTitle");

  let content: ReactNode;
  if (viewer.status === "guest") content = <SignInRequired />;
  else if (viewer.status === "loading" || resource.loading) content = <FormSkeleton />;
  else if (mode === "create" && !viewer.canCreate) content = <EmptyState icon="ban" title={t("forbiddenTitle")} description={t("forbiddenCreate")} />;
  else if (resource.error) {
    content = statusOf(resource.error) === 404 ? (
      <EmptyState icon="calendar" title={t("notFoundTitle")}>
        <Link href="/events" className={buttonClass("secondary")}>{t("backToEvents")}</Link>
      </EmptyState>
    ) : (
      <ErrorState error={resource.error} retry={resource.reload} title={tState("eventErrorTitle")} />
    );
  } else if (mode === "edit" && resource.data) {
    const event = resource.data;
    const phase = phaseOf(event, now);
    const back = (
      <Link href={{ pathname: "/events/[eventId]", params: { eventId: event.id } }} className={buttonClass("secondary")}>
        {t("backToEvent")}
      </Link>
    );
    if (event.organizerId !== viewer.accountId) content = <EmptyState icon="ban" title={t("forbiddenTitle")} description={t("forbiddenEdit")}>{back}</EmptyState>;
    else if (phase !== "upcoming") content = <EmptyState icon="clock" title={t("lockedTitle")} description={t(`locked.${phase}`)}>{back}</EmptyState>;
    else content = <EventForm mode="edit" event={event} />;
  } else if (mode === "create") content = <EventForm mode="create" />;

  return (
    <>
      <EventHeading title={title} description={mode === "edit" ? t("editDescription") : undefined} />
      {/* Geri bağlantısı: Oyun detayındaki "Oyunlara dön" ile aynı görünüm (kırmızı metin, sol ok, hover'da alt çizgi). */}
      {mode === "create" ? (
        <Link href="/events" className="-mt-3 mb-3 inline-flex min-h-11 items-center gap-2 text-brand-text underline-offset-4 hover:underline">
          <Icon name="arrowRight" width={16} height={16} className="rotate-180" />
          {t("backToEvents")}
        </Link>
      ) : null}
      {content}
    </>
  );
}

/** Taslağı kaydetmeden önce doğrular. Sunucunun alan hatalarını da ilgili girdilerle eşleştirir. */
function EventForm({ mode, event }: { mode: "create" | "edit"; event?: EventDetail }) {
  const t = useTranslations("Event.form");
  const tType = useTranslations("Event.type");
  const tPlatform = useTranslations("Event.platform");
  const labels = useDateLabels();
  const router = useRouter();
  const id = useId();
  const formRef = useRef<HTMLFormElement>(null);
  const [draft, setDraft] = useState<EventDraft>(() => (event ? draftFrom(event) : emptyDraft));
  const [showIssues, setShowIssues] = useState(false);
  const save = useAction((body: ReturnType<typeof toWriteBody>) => (mode === "create" ? createEvent(body) : updateEvent((event as EventDetail).id, body)));
  const issues = validateDraft(draft, { mode, participantCount: event?.participantCount });
  const today = dayKey(new Date());
  // Seçili oyun bir kez çözülür; seçici ve önizleme aynı sonucu kullanır (oyun kartı için tek istek).
  const game = useGames([draft.gameId || null])(draft.gameId || null);

  // Sunucunun reddettiği alanlar (400 `violations`, 409 kapasite) form alanında da işaretlenir.
  const serverFields = new Set(invalidFieldsOf(save.error));
  if (codeOf(save.error) === "CAPACITY_BELOW_PARTICIPANTS") serverFields.add("capacity");
  const fieldIssue = (field: EventField): EventIssue | "server" | undefined => (showIssues && issues[field]) || (serverFields.has(field) ? "server" : undefined);
  const describe = (field: EventField, issue: EventIssue | "server") =>
    t(`issue.${issue}`, { max: field === "title" ? TITLE_MAX : field === "description" ? DESCRIPTION_MAX : CAPACITY_MAX, count: event?.participantCount ?? 0 });

  const update = (patch: Partial<EventDraft>) => {
    setDraft((previous) => ({ ...previous, ...patch }));
    save.clearError();
  };

  // Aynı günde bitiş başlangıçtan sonra olmalı: başlangıç ya da bitiş değişince bitiş denetlenir, geçersizse ilk uygun
  // adıma taşınıp bildirilir; o gün uygun saat kalmadıysa bitiş tarihinin değişmesi istenir.
  const [endNotice, setEndNotice] = useState<string | null>(null);
  const updateTimes = (patch: { startsAt?: string; endsAt?: string }) => {
    const startsAt = patch.startsAt ?? draft.startsAt;
    const check = constrainEnd(startsAt, patch.endsAt ?? draft.endsAt);
    update({ startsAt, endsAt: check.endsAt });
    setEndNotice(check.status === "moved" ? t("endMoved", { time: check.endsAt.slice(11) }) : check.status === "noSlot" ? t("endNoSlot") : null);
  };

  const field = (name: EventField) => {
    const issue = fieldIssue(name);
    return {
      invalid: issue !== undefined,
      errorId: `${id}-${name}-error`,
      error: issue ? <FieldError id={`${id}-${name}-error`}>{describe(name, issue)}</FieldError> : null
    };
  };
  const titleField = field("title");
  const descriptionField = field("description");
  const startField = field("startsAt");
  const endField = field("endsAt");
  const capacityField = field("capacity");
  const typeField = field("type");

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start xl:grid-cols-[minmax(0,1fr)_26rem]">
      <form
        ref={formRef}
        noValidate
        className="min-w-0 space-y-5"
        onSubmit={async (submit) => {
          submit.preventDefault();
          setShowIssues(true);
          const first = FIELD_ORDER.find((name) => issues[name]);
          if (first) {
            formRef.current?.querySelector<HTMLElement>(`[data-field="${first}"] input, [data-field="${first}"] textarea, [data-field="${first}"] button`)?.focus();
            return;
          }
          const result = await save.run(toWriteBody(draft, mode));
          if (result.ok) {
            router.replace({ pathname: "/events/[eventId]", params: { eventId: result.value.id }, query: { notice: mode === "create" ? "created" : "saved" } });
          }
        }}
      >
        {mode === "edit" ? (
          <p className="flex items-start gap-2 rounded-control border border-border bg-surface-elevated px-3 py-2.5 text-sm text-text-secondary">
            <Icon name="info" className="mt-0.5 size-4 shrink-0 text-brand-text" />
            {t("replaceNote")}
          </p>
        ) : null}

        <Section icon="tag" title={t("typeSection")}>
          {mode === "create" ? (
            <fieldset data-field="type" aria-describedby={typeField.invalid ? typeField.errorId : undefined}>
              <legend className="sr-only">{t("type")}</legend>
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 2xl:grid-cols-5">
                {EVENT_TYPES.map((type) => (
                  <label
                    key={type}
                    className={cn(
                      "ltz-evt-choice group relative flex min-h-28 cursor-pointer flex-col items-start gap-2 rounded-xl border border-border bg-surface-elevated p-3.5 transition-colors hover:border-control-border",
                      "has-[:checked]:border-primary has-[:checked]:bg-primary/10 has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-focus"
                    )}
                  >
                    <input type="radio" name={`${id}-type`} value={type} checked={draft.type === type} onChange={() => update({ type })} className="sr-only" />
                    <span className="flex size-10 items-center justify-center rounded-control border border-border bg-surface text-text-secondary group-has-[:checked]:border-primary/60 group-has-[:checked]:text-brand-text">
                      <TypeIcon type={type} className="size-5" />
                    </span>
                    <span className="text-sm font-semibold text-text-primary">{tType(type)}</span>
                    <span className="text-xs leading-5 text-text-secondary">{t(`typeHint.${type}`)}</span>
                    <Icon name="check" className="absolute end-3 top-3 hidden size-4 text-brand-text group-has-[:checked]:block" />
                  </label>
                ))}
              </div>
              {draft.type === "POLL" ? (
                <p className="mt-3 flex items-start gap-1.5 text-xs text-text-secondary">
                  <Icon name="info" className="mt-0.5 size-3.5 shrink-0" />
                  {t("pollHint")}
                </p>
              ) : null}
              {typeField.error}
            </fieldset>
          ) : (
            <div className="flex flex-wrap items-center gap-2">
              <TypeBadge type={event?.type as EventType} />
              <span className="text-xs text-text-secondary">{t("typeLocked")}</span>
            </div>
          )}
        </Section>

        <Section icon="fileText" title={t("basics")}>
          <div data-field="title">
            <label htmlFor={`${id}-title`} className={labelClass}>{t("title")}</label>
            <input
              id={`${id}-title`}
              className={inputClass}
              value={draft.title}
              maxLength={TITLE_MAX + INPUT_OVERFLOW_ALLOWANCE}
              autoComplete="off"
              placeholder={t("titlePlaceholder")}
              onChange={(change) => update({ title: change.target.value.replace(/[\r\n]+/g, " ") })}
              aria-invalid={titleField.invalid || undefined}
              aria-describedby={cn(`${id}-title-count`, titleField.invalid && titleField.errorId)}
            />
            <Counter id={`${id}-title-count`} value={draft.title.trim().length} max={TITLE_MAX} />
            {titleField.error}
          </div>

          <GamePicker label={t("game")} value={draft.gameId} selected={game} onChange={(gameId) => update({ gameId })} />

          <div data-field="description">
            <label htmlFor={`${id}-description`} className={labelClass}>{t("description")}</label>
            <textarea
              id={`${id}-description`}
              className={cn(inputClass, "min-h-36 resize-y leading-6")}
              value={draft.description}
              maxLength={DESCRIPTION_MAX + 100}
              placeholder={t("descriptionPlaceholder")}
              onChange={(change) => update({ description: change.target.value })}
              aria-invalid={descriptionField.invalid || undefined}
              aria-describedby={cn(`${id}-description-count`, descriptionField.invalid && descriptionField.errorId)}
            />
            <Counter id={`${id}-description-count`} value={draft.description.trim().length} max={DESCRIPTION_MAX} />
            {descriptionField.error}
          </div>
        </Section>

        <Section icon="calendar" title={t("schedule")} note={t("timezone", { zone: Intl.DateTimeFormat().resolvedOptions().timeZone })}>
          <div className="grid gap-4 2xl:grid-cols-2">
            <div data-field="startsAt">
              <label htmlFor={`${id}-start`} className={labelClass}>{t("startsAt")}</label>
              <EventDateTimeField
                labels={labels}
                id={`${id}-start`}
                label={t("startsAt")}
                defaultValue={draft.startsAt}
                defaultTime="20:00"
                min={today}
                onValueChange={(startsAt) => updateTimes({ startsAt })}
                invalid={startField.invalid}
                describedBy={startField.invalid ? startField.errorId : undefined}
              />
              {startField.error}
            </div>
            <div data-field="endsAt">
              <label htmlFor={`${id}-end`} className={labelClass}>{t("endsAt")}</label>
              <EventDateTimeField
                labels={labels}
                id={`${id}-end`}
                label={t("endsAt")}
                defaultValue={draft.endsAt}
                value={draft.endsAt}
                after={draft.startsAt}
                defaultTime="22:00"
                min={draft.startsAt ? draft.startsAt.slice(0, 10) : today}
                onValueChange={(endsAt) => updateTimes({ endsAt })}
                invalid={endField.invalid}
                describedBy={cn(endField.invalid && endField.errorId, endNotice && `${id}-end-notice`) || undefined}
              />
              {/* Canlı bölge hep yerinde durur ki bildirim ekran okuyucuya duyurulsun. */}
              <p id={`${id}-end-notice`} role="status" className="mt-1.5 flex items-start gap-1.5 text-xs leading-5 text-text-secondary empty:mt-0">
                {endNotice ? (
                  <>
                    <Icon name="info" className="mt-0.5 size-3.5 shrink-0 text-brand-text" />
                    <span>{endNotice}</span>
                  </>
                ) : null}
              </p>
              {endField.error}
            </div>
          </div>
        </Section>

        <Section icon="desktop" title={t("details")}>
          <div className="grid gap-4 md:grid-cols-2">
            <div>
              <span id={`${id}-platforms-label`} className={labelClass}>{t("platforms")}</span>
              <MultiSelect
                aria-labelledby={`${id}-platforms-label`}
                placeholder={t("platformsNone")}
                value={draft.platforms}
                onChange={(platforms) => update({ platforms: platforms as EventPlatform[] })}
                options={EVENT_PLATFORMS.map((platform) => ({ value: platform, label: tPlatform(platform) }))}
              />
            </div>
            <div data-field="capacity">
              <label htmlFor={`${id}-capacity`} className={labelClass}>{t("capacity")}</label>
              <input
                id={`${id}-capacity`}
                className={cn(ovalControlClass, ovalControlSize.md, "placeholder:text-text-secondary aria-invalid:border-primary")}
                inputMode="numeric"
                pattern="[0-9]*"
                value={draft.capacity}
                placeholder={t("capacityPlaceholder")}
                onChange={(change) => update({ capacity: change.target.value.replace(/\D/g, "").slice(0, String(CAPACITY_MAX).length) })}
                aria-invalid={capacityField.invalid || undefined}
                aria-describedby={cn(mode === "edit" && event && `${id}-capacity-hint`, capacityField.invalid && capacityField.errorId) || undefined}
              />
              {mode === "edit" && event ? (
                <p id={`${id}-capacity-hint`} className="mt-1 text-xs text-text-secondary">
                  {t("capacityHintEdit", { count: event.participantCount })}
                </p>
              ) : null}
              {capacityField.error}
            </div>
          </div>
        </Section>

        <ActionError error={save.error} operation={mode === "create" ? "create" : "update"} />
        <div className="flex flex-wrap items-center justify-end gap-3 border-t border-border pt-5">
          <Link
            href={event ? { pathname: "/events/[eventId]", params: { eventId: event.id } } : "/events"}
            className={cn(buttonClass("secondary", "md", "h-11 min-w-32"), save.pending && "pointer-events-none opacity-55")}
            aria-disabled={save.pending || undefined}
          >
            {t("cancel")}
          </Link>
          <button type="submit" className={buttonClass("primary", "md", "h-11 min-w-44")} disabled={save.pending} aria-busy={save.pending}>
            <Icon name={mode === "create" ? "plus" : "check"} className="size-4" />
            {save.pending ? t("saving") : mode === "create" ? t("submitCreate") : t("submitEdit")}
          </button>
        </div>
      </form>

      <DraftPreview
        draft={draft}
        participantCount={event?.participantCount ?? 0}
        gameTitle={game.state === "found" ? game.value.title : null}
        coverUrl={draft.gameId ? coverOf(game) : null}
      />
    </div>
  );
}

/**
 * Canlı önizleme: form doldukça etkinlik kartının nasıl görüneceğini gösterir. Yalnız görsel yardımdır (ekran okuyucuda gizli;
 * aynı bilgiler formda zaten okunur). Oyun kapağı Game Service'ten gelir; oyun yoksa tür sahnesi çizilir. `memo`: taslak değişmeden
 * (ör. kaydetme durumu, hata) yeniden çizilmez; oyun bilgisi bu yüzden düz değer olarak gelir.
 */
const DraftPreview = memo(function DraftPreview({
  draft,
  participantCount,
  gameTitle,
  coverUrl
}: {
  draft: EventDraft;
  participantCount: number;
  gameTitle: string | null;
  coverUrl: string | null;
}) {
  const t = useTranslations("Event.form");
  const tCard = useTranslations("Event.card");
  const platforms = usePlatformLabels();
  const headingId = useId();
  const startsAt = localToIso(draft.startsAt);
  const endsAt = localToIso(draft.endsAt);
  const capacity = /^\d+$/.test(draft.capacity.trim()) && Number(draft.capacity) > 0 ? Number(draft.capacity) : null;
  const type: EventType = draft.type || "OTHER";

  return (
    <aside aria-labelledby={headingId} className="min-w-0 space-y-3 lg:sticky lg:top-24">
      <div>
        <h2 id={headingId} className="flex items-center gap-2 font-display text-lg font-semibold text-text-primary">
          <Icon name="eye" className="size-5 text-brand-text" />
          {t("preview")}
        </h2>
        <p className="mt-1 text-sm text-text-secondary">{t("previewNote")}</p>
      </div>
      <div aria-hidden="true" className={cn(panel, "overflow-hidden")}>
        <EventCover type={type} coverUrl={coverUrl} className="aspect-[16/8] border-b border-border" sizes="26rem">
          <div className="absolute inset-x-0 top-0 flex items-start justify-between gap-2 p-3">
            {draft.type ? <TypeBadge type={draft.type} solid /> : <span />}
            <Chip tone="warning" solid>
              <Icon name="clock" className="size-3.5" />
              {tCard("previewBadge")}
            </Chip>
          </div>
        </EventCover>
        <div className="space-y-3 p-4">
          <p className={cn("font-display text-lg leading-snug font-semibold break-words", draft.title.trim() ? "text-text-primary" : "text-text-secondary")}>
            {draft.title.trim() || t("previewTitle")}
          </p>
          {startsAt && endsAt ? (
            <EventStats startsAt={startsAt} endsAt={endsAt} participantCount={participantCount} capacity={capacity} remainingCapacity={capacity === null ? null : Math.max(0, capacity - participantCount)} open />
          ) : (
            <p className="flex items-center gap-2 border-y border-border py-3 text-sm text-text-secondary">
              <Icon name="calendar" className="size-4 text-brand-text" />
              {t("previewNoDate")}
            </p>
          )}
          {draft.description.trim() ? <p className="line-clamp-4 text-sm leading-6 whitespace-pre-line text-text-secondary">{draft.description.trim()}</p> : null}
          <dl className="space-y-1.5 text-sm text-text-secondary">
            {draft.gameId ? (
              <div className="flex min-w-0 items-center gap-2">
                <dt className="sr-only">{tCard("game")}</dt>
                <Icon name="gamepad" className="size-4 shrink-0" />
                <dd className="truncate font-medium text-text-primary">{gameTitle ?? tCard("gameLoading")}</dd>
              </div>
            ) : null}
            {draft.platforms.length > 0 ? (
              <div className="flex min-w-0 items-center gap-2">
                <dt className="sr-only">{tCard("platforms")}</dt>
                <Icon name="desktop" className="size-4 shrink-0" />
                <dd className="truncate">{platforms(EVENT_PLATFORMS.filter((platform) => draft.platforms.includes(platform)))}</dd>
              </div>
            ) : null}
          </dl>
        </div>
      </div>
    </aside>
  );
});

function Section({ icon, title, note, children }: { icon: IconName; title: string; note?: string; children: ReactNode }) {
  const id = useId();
  return (
    <section aria-labelledby={id} className={cn(panel, "space-y-4 p-4 sm:p-6")}>
      <div>
        <h2 id={id} className="flex items-center gap-2.5 font-display text-lg font-semibold text-text-primary">
          <Icon name={icon} className="size-5 text-brand-text" />
          {title}
        </h2>
        {note ? <p className="mt-1 text-sm text-text-secondary">{note}</p> : null}
      </div>
      {children}
    </section>
  );
}

/** Düzenlenecek etkinlik yüklenirken boş bir oluşturma formunun görünmesini önler. */
function FormSkeleton() {
  const t = useTranslations("Event.state");
  return (
    <div role="status" className="grid gap-6 motion-safe:animate-pulse lg:grid-cols-[minmax(0,1fr)_22rem]">
      <span className="sr-only">{t("loading")}</span>
      <div className="space-y-5">
        {[0, 1].map((index) => (
          <div key={index} aria-hidden="true" className={cn(panel, "space-y-3 p-6")}>
            <div className="h-4 w-1/4 rounded-control bg-surface-elevated" />
            <div className="h-10 rounded-control bg-surface-elevated" />
            <div className="h-24 rounded-control bg-surface-elevated" />
          </div>
        ))}
      </div>
      <div aria-hidden="true" className={cn(panel, "h-80")} />
    </div>
  );
}
