"use client";

import { useId, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useResource } from "../hooks/use-resource";
import { INPUT_OVERFLOW_ALLOWANCE, POLL_OPTIONS_MIN, POLL_OPTIONS_MAX, POLL_OPTION_MAX, POLL_QUESTION_MAX, validatePoll, type PollIssue } from "../schemas/event-form";
import { fetchPoll, savePoll, votePoll } from "../services/event-api";
import { statusOf } from "../services/event-errors";
import type { EventPhase } from "../services/event-time";
import type { EventPoll } from "../types/event.types";
import { ActionError, Chip, Counter, ErrorState, FieldError, SectionHeading, SuccessNote, inputClass, labelClass, panel } from "./event-ui";

/**
 * Topluluk oylaması (EVT-20). Yalnız `POLL` türündeki etkinlikte vardır. Oylamayı düzenleyici yazar; ilk oydan sonra
 * değiştirilemez (`POLL_LOCKED`). Oy yalnız etkinlik sürerken verilir ve bitene kadar değiştirilebilir. Sonuçlar yalnız
 * etkinlik bitince gelir: `results` boşken sayı ya da yüzde GÖSTERİLMEZ.
 */
export function EventPollSection({ eventId, phase, isOrganizer }: { eventId: string; phase: EventPhase; isOrganizer: boolean }) {
  const t = useTranslations("Event.poll");
  const resource = useResource(`poll:${eventId}`, (signal) => fetchPoll(eventId, signal));
  const [editing, setEditing] = useState(false);
  const missing = statusOf(resource.error) === 404;
  const closed = phase === "ended" || phase === "cancelled";
  const canEdit = isOrganizer && !closed;

  let body;
  if (resource.loading) {
    body = (
      <div role="status" className="space-y-3 motion-safe:animate-pulse">
        <span className="sr-only">{t("loading")}</span>
        <div aria-hidden="true" className="h-6 w-2/3 rounded-control bg-surface-elevated" />
        {[0, 1, 2].map((index) => (
          <div key={index} aria-hidden="true" className="h-16 rounded-xl bg-surface-elevated" />
        ))}
      </div>
    );
  } else if (resource.error && !missing) {
    body = <ErrorState error={resource.error} retry={resource.reload} operation="poll" title={t("errorTitle")} inline />;
  } else if (editing || (missing && canEdit)) {
    body = (
      <PollEditor
        eventId={eventId}
        initial={resource.data}
        onSaved={(poll) => {
          resource.set(poll);
          setEditing(false);
        }}
        onCancel={resource.data ? () => setEditing(false) : undefined}
      />
    );
  } else if (missing || !resource.data) {
    body = <p className="text-sm text-text-secondary">{closed ? t("noneClosed") : t("none")}</p>;
  } else {
    body = <PollView eventId={eventId} poll={resource.data} phase={phase} onChange={resource.set} />;
  }

  return (
    <section aria-labelledby="event-poll" className={cn(panel, "p-5 sm:p-6")}>
      <SectionHeading
        id="event-poll"
        icon="chart"
        title={t("title")}
        action={
          canEdit && resource.data && !editing ? (
            <button type="button" className={buttonClass("ghost", "sm")} onClick={() => setEditing(true)}>
              <Icon name="pencil" className="size-4" />
              {t("edit")}
            </button>
          ) : null
        }
      />
      {body}
    </section>
  );
}

/** Oylamanın durumu: açık / başlayınca açılacak / sonuçlar / sonuç bekleniyor. Renk tek başına anlam taşımaz. */
function PollStatus({ poll, phase }: { poll: EventPoll; phase: EventPhase }) {
  const t = useTranslations("Event.poll");
  if (poll.results) {
    return (
      <Chip tone="success">
        <Icon name="check" className="size-3.5" />
        {t("statusResults")}
      </Chip>
    );
  }
  if (poll.votingOpen) {
    return (
      <Chip tone="brand">
        <Icon name="play" className="size-3.5" />
        {t("statusOpen")}
      </Chip>
    );
  }
  return (
    <Chip tone={phase === "upcoming" ? "warning" : "neutral"}>
      <Icon name="clock" className="size-3.5" />
      {phase === "upcoming" ? t("statusSoon") : t("statusClosed")}
    </Chip>
  );
}

function Question({ text }: { text: string }) {
  return <p className="font-display text-xl leading-snug font-semibold break-words text-text-primary sm:text-2xl">{text}</p>;
}

/** Kişisel seçimi toplu sonuçlardan ayırır. Oy kaydedilince sunucunun döndürdüğü güncel oylamayı kullanır. */
function PollView({ eventId, poll, phase, onChange }: { eventId: string; poll: EventPoll; phase: EventPhase; onChange: (poll: EventPoll) => void }) {
  const t = useTranslations("Event.poll");
  const locale = useLocale();
  const id = useId();
  const [choice, setChoice] = useState(poll.myVoteOptionId ?? "");
  const [saved, setSaved] = useState(false);
  const vote = useAction((optionId: string) => votePoll(eventId, optionId));

  if (poll.results) {
    const total = poll.results.totalVotes;
    const votesOf = (optionId: string) => poll.results?.options.find((option) => option.optionId === optionId)?.votes ?? 0;
    const top = Math.max(0, ...poll.options.map((option) => votesOf(option.id)));
    return (
      <div>
        <div className="flex flex-wrap items-center gap-2">
          <PollStatus poll={poll} phase={phase} />
          <span className="text-sm text-text-secondary">{t("totalVotes", { count: total })}</span>
        </div>
        <div className="mt-3">
          <Question text={poll.question} />
        </div>
        <ul className="mt-5 space-y-2.5">
          {poll.options.map((option) => {
            const votes = votesOf(option.id);
            const percent = total > 0 ? Math.round((votes / total) * 100) : 0;
            const mine = poll.myVoteOptionId === option.id;
            const leading = total > 0 && votes === top;
            return (
              <li key={option.id} className={cn("relative overflow-hidden rounded-xl border bg-surface-elevated", mine ? "border-primary/70" : "border-border")}>
                <span aria-hidden="true" className={cn("absolute inset-y-0 start-0", mine ? "bg-primary/15" : "bg-text-secondary/10")} style={{ width: `${percent}%` }} />
                <div className="relative flex flex-wrap items-center gap-x-3 gap-y-1 px-4 py-3.5">
                  <span className={cn("min-w-0 flex-1 text-base break-words text-text-primary", leading && "font-semibold")}>{option.label}</span>
                  {leading ? (
                    <Chip tone="warning">
                      <Icon name="star" className="size-3.5" />
                      {t("leading")}
                    </Chip>
                  ) : null}
                  {mine ? (
                    <Chip tone="brand">
                      <Icon name="check" className="size-3.5" />
                      {t("yourVote")}
                    </Chip>
                  ) : null}
                  <span className="shrink-0 text-sm text-text-secondary tabular-nums">
                    <span className="me-2 font-display text-lg font-bold text-text-primary">{new Intl.NumberFormat(locale, { style: "percent" }).format(percent / 100)}</span>
                    {t("votes", { count: votes })}
                  </span>
                </div>
                <div
                  role="meter"
                  aria-label={t("resultMeter", { option: option.label })}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={percent}
                  className="relative h-1 bg-surface"
                >
                  <div className={cn("h-full", mine ? "bg-primary" : "bg-text-secondary/60")} style={{ width: `${percent}%` }} />
                </div>
              </li>
            );
          })}
        </ul>
      </div>
    );
  }

  if (!poll.votingOpen) {
    return (
      <div>
        <PollStatus poll={poll} phase={phase} />
        <div className="mt-3">
          <Question text={poll.question} />
        </div>
        <ul className="mt-5 space-y-2.5">
          {poll.options.map((option) => (
            <li key={option.id} className={cn("flex flex-wrap items-center gap-3 rounded-xl border bg-surface-elevated px-4 py-3.5 text-base text-text-primary", poll.myVoteOptionId === option.id ? "border-primary/70" : "border-border")}>
              <span className="min-w-0 flex-1 break-words">{option.label}</span>
              {poll.myVoteOptionId === option.id ? (
                <Chip tone="brand">
                  <Icon name="check" className="size-3.5" />
                  {t("yourVote")}
                </Chip>
              ) : null}
            </li>
          ))}
        </ul>
        <p className="mt-4 flex items-center gap-1.5 text-sm text-text-secondary">
          <Icon name="clock" className="size-4 shrink-0" />
          {phase === "upcoming" ? t("opensAtStart") : phase === "cancelled" ? t("cancelledNoResults") : t("resultsPending")}
        </p>
      </div>
    );
  }

  return (
    <form
      onSubmit={async (event) => {
        event.preventDefault();
        if (!choice) return;
        setSaved(false);
        const result = await vote.run(choice);
        if (result.ok) {
          onChange(result.value);
          setSaved(true);
        }
      }}
      className="space-y-4"
    >
      <fieldset disabled={vote.pending}>
        <legend className="w-full">
          <span className="mb-3 flex">
            <PollStatus poll={poll} phase={phase} />
          </span>
          <Question text={poll.question} />
        </legend>
        <div className="mt-5 space-y-2.5">
          {poll.options.map((option) => {
            const mine = poll.myVoteOptionId === option.id;
            return (
              <label
                key={option.id}
                className={cn(
                  "ltz-evt-choice flex min-h-14 cursor-pointer items-center gap-4 rounded-xl border border-border bg-surface-elevated px-4 py-3 transition-colors hover:border-control-border",
                  "has-[:checked]:border-primary has-[:checked]:bg-primary/10 has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-focus"
                )}
              >
                <input
                  type="radio"
                  name={`${id}-poll`}
                  value={option.id}
                  checked={choice === option.id}
                  onChange={() => {
                    setChoice(option.id);
                    setSaved(false);
                    vote.clearError();
                  }}
                  className="peer sr-only"
                />
                <span aria-hidden="true" className="flex size-5 shrink-0 items-center justify-center rounded-full border-2 border-control-border peer-checked:border-primary">
                  <span className={cn("size-2.5 rounded-full", choice === option.id ? "bg-primary" : "bg-transparent")} />
                </span>
                <span className="min-w-0 flex-1 text-base font-medium break-words text-text-primary">{option.label}</span>
                {mine ? (
                  <Chip tone="brand">
                    <Icon name="check" className="size-3.5" />
                    {t("yourVote")}
                  </Chip>
                ) : null}
              </label>
            );
          })}
        </div>
      </fieldset>
      <p className="flex items-start gap-1.5 text-sm text-text-secondary">
        <Icon name="eyeOff" className="mt-0.5 size-4 shrink-0" />
        {t("resultsAfterEnd")}
      </p>
      <ActionError error={vote.error} operation="vote" />
      {saved ? <SuccessNote>{t("voted")}</SuccessNote> : null}
      <button type="submit" className={buttonClass("primary", "md", "h-11 w-full sm:w-auto sm:min-w-48")} disabled={!choice || choice === poll.myVoteOptionId || vote.pending} aria-busy={vote.pending}>
        <Icon name="check" className="size-4" />
        {vote.pending ? t("voting") : poll.myVoteOptionId ? t("changeVote") : t("vote")}
      </button>
    </form>
  );
}

/** Seçenek sırasını korur, soru ve seçenek hatalarını kaydetmeden önce gösterir. */
function PollEditor({ eventId, initial, onSaved, onCancel }: { eventId: string; initial?: EventPoll; onSaved: (poll: EventPoll) => void; onCancel?: () => void }) {
  const t = useTranslations("Event.poll");
  const id = useId();
  const [question, setQuestion] = useState(initial?.question ?? "");
  const [options, setOptions] = useState<string[]>(initial ? initial.options.map((option) => option.label) : Array.from({ length: POLL_OPTIONS_MIN }, () => ""));
  const [showIssues, setShowIssues] = useState(false);
  const save = useAction((values: string[]) => savePoll(eventId, question.trim(), values));
  const check = validatePoll(question, options);
  const issueText = (issue: PollIssue) => t(`issue.${issue}`, { question: POLL_QUESTION_MAX, option: POLL_OPTION_MAX });

  return (
    <form
      noValidate
      className="space-y-4"
      onSubmit={async (event) => {
        event.preventDefault();
        setShowIssues(true);
        if (check.question || check.options) return;
        const result = await save.run(check.values);
        if (result.ok) onSaved(result.value);
      }}
    >
      <p className="flex items-start gap-1.5 text-sm text-text-secondary">
        <Icon name="info" className="mt-0.5 size-4 shrink-0" />
        {t("lockNote")}
      </p>
      <div>
        <label htmlFor={`${id}-q`} className={labelClass}>{t("question")}</label>
        <input
          id={`${id}-q`}
          className={inputClass}
          value={question}
          maxLength={POLL_QUESTION_MAX + INPUT_OVERFLOW_ALLOWANCE}
          onChange={(event) => setQuestion(event.target.value)}
          aria-invalid={showIssues && check.question ? true : undefined}
          aria-describedby={`${id}-qc${showIssues && check.question ? ` ${id}-qe` : ""}`}
        />
        <Counter id={`${id}-qc`} value={question.trim().length} max={POLL_QUESTION_MAX} />
        {showIssues && check.question ? <FieldError id={`${id}-qe`}>{issueText(check.question)}</FieldError> : null}
      </div>
      <fieldset aria-describedby={showIssues && check.options ? `${id}-oe` : undefined}>
        <legend className={labelClass}>{t("options")}</legend>
        <ol className="space-y-2">
          {options.map((option, index) => (
            <li key={index} className="flex items-center gap-2">
              <label htmlFor={`${id}-o${index}`} className="sr-only">{t("optionLabel", { number: index + 1 })}</label>
              <span aria-hidden="true" className="flex size-8 shrink-0 items-center justify-center rounded-control border border-border bg-surface-elevated text-sm font-semibold text-text-secondary tabular-nums">{index + 1}</span>
              <input
                id={`${id}-o${index}`}
                className={inputClass}
                value={option}
                maxLength={POLL_OPTION_MAX + INPUT_OVERFLOW_ALLOWANCE}
                onChange={(event) => setOptions(options.map((value, position) => (position === index ? event.target.value : value)))}
              />
              <button
                type="button"
                className={buttonClass("ghost", "sm", "shrink-0")}
                onClick={() => setOptions(options.filter((_, position) => position !== index))}
                disabled={options.length <= POLL_OPTIONS_MIN}
                aria-label={t("removeOption", { number: index + 1 })}
              >
                <Icon name="trash" className="size-4" />
              </button>
            </li>
          ))}
        </ol>
        {showIssues && check.options ? <FieldError id={`${id}-oe`}>{issueText(check.options)}</FieldError> : null}
        <button type="button" className={buttonClass("secondary", "sm", "mt-3")} onClick={() => setOptions([...options, ""])} disabled={options.length >= POLL_OPTIONS_MAX}>
          <Icon name="plus" className="size-4" />
          {t("addOption")}
        </button>
      </fieldset>
      <ActionError error={save.error} operation="poll" />
      <div className="flex flex-wrap gap-2">
        <button type="submit" className={buttonClass("primary")} disabled={save.pending} aria-busy={save.pending}>
          {save.pending ? t("saving") : t("save")}
        </button>
        {onCancel ? (
          <button type="button" className={buttonClass("ghost")} onClick={onCancel} disabled={save.pending}>
            {t("cancelEdit")}
          </button>
        ) : null}
      </div>
    </form>
  );
}
