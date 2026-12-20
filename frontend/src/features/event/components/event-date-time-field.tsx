"use client";

import { useEffect, useId, useMemo, useRef, useState, type KeyboardEvent, type RefObject } from "react";
import { DatePicker } from "@/shared/components/ui/date-picker";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import type { TimeLabels } from "../hooks/use-date-labels";
import { TIME_STEP_MINUTES, endTimeFloor } from "../schemas/event-form";

const pad = (value: number) => String(value).padStart(2, "0");
const HOURS = Array.from({ length: 24 }, (_, hour) => pad(hour));
const BASE_MINUTES = Array.from({ length: 60 / TIME_STEP_MINUTES }, (_, step) => pad(step * TIME_STEP_MINUTES));
/** Panelin yaklaşık yüksekliği ve yüzen üst çubuk payı (px); altta yer yoksa panel yukarı açılır. */
const PANEL_HEIGHT = 340;
const HEADER_SPACE = 88;

/** Yerel tarih ve saati ayrı alanlara böler. Henüz tarih seçilmemişse varsayılan saati korur. */
function split(value: string, fallback: string): { date: string; hour: string; minute: string } {
  const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})/.exec(value);
  if (match) return { date: match[1], hour: match[2], minute: match[3] };
  const [hour = "23", minute = "59"] = fallback.split(":");
  return { date: "", hour, minute };
}

/**
 * Etkinlik formu tarih + saat alanı. Tarih ortak {@link DatePicker} ile; saat ve dakika tek bir açılır panelde, yan yana iki
 * listeden seçilir (24 saat). Değer ve davranış ortak `DateTimePicker` ile aynıdır: yerel `yyyy-mm-ddTHH:mm`, tarih yokken boş,
 * dakikalar 5'er adım (kayıtlı değer adım dışındaysa listeye eklenir). Ortak bileşen Content/Hardware'de kullanıldığı için
 * değiştirilmedi; bu alan yalnız Event'e aittir.
 */
export function EventDateTimeField({
  labels,
  id,
  label,
  defaultValue = "",
  defaultTime = "23:59",
  min,
  value,
  after,
  onValueChange,
  invalid,
  describedBy
}: {
  labels: TimeLabels;
  id: string;
  /** Alanın görünür etiketi ("Başlangıç"); saat düğmesinin erişilebilir adına eklenir. */
  label: string;
  defaultValue?: string;
  defaultTime?: string;
  min?: string;
  /** Verilirse üst bileşenin düzelttiği değer (ör. bitişin başlangıçtan sonraya taşınması) alana yansır. */
  value?: string;
  /** Bitiş alanı için başlangıç değeri: aynı günde başlangıç saati ve öncesi seçilemez. */
  after?: string;
  onValueChange?: (local: string) => void;
  invalid?: boolean;
  describedBy?: string;
}) {
  const [state, setState] = useState(() => split(value ?? defaultValue, defaultTime));
  const minutes = useMemo(() => (BASE_MINUTES.includes(state.minute) ? BASE_MINUTES : [...BASE_MINUTES, state.minute].sort()), [state.minute]);

  // Üst bileşen değeri değiştirdiyse alan onu izler (React'in "önceki değere göre durum ayarlama" kalıbı; döngü yok,
  // eşitlenince koşul düşer).
  const incoming = value === undefined ? null : /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})$/.exec(value);
  if (incoming && value !== `${state.date}T${state.hour}:${state.minute}`) setState({ date: incoming[1], hour: incoming[2], minute: incoming[3] });

  const floor = after ? endTimeFloor(after, state.date) : null;
  const allowed = (hour: string, minute: string) => floor === null || `${hour}:${minute}` > floor;

  function update(next: Partial<typeof state>) {
    const merged = { ...state, ...next };
    // Aynı günde izinli bir saate geçilip dakika geçersiz kaldıysa o saatin ilk uygun dakikası alınır (06:05 → 06:15).
    if (next.hour !== undefined && !allowed(merged.hour, merged.minute)) merged.minute = minutes.find((minute) => allowed(merged.hour, minute)) ?? merged.minute;
    setState(merged);
    onValueChange?.(merged.date ? `${merged.date}T${merged.hour}:${merged.minute}` : "");
  }

  return (
    <div className="grid grid-cols-[minmax(0,1fr)_8.5rem] items-start gap-2">
      <DatePicker labels={labels} id={id} value={state.date} onValueChange={(date) => update({ date })} min={min} invalid={invalid} describedBy={describedBy} className="rounded-xl bg-background" />
      <TimePicker
        labels={labels}
        label={label}
        hour={state.hour}
        minute={state.minute}
        minutes={minutes}
        disabled={state.date === ""}
        invalid={invalid}
        hint={floor === null ? null : labels.afterStart(floor)}
        isHourDisabled={(hour) => !minutes.some((minute) => allowed(hour, minute))}
        isMinuteDisabled={(minute) => !allowed(state.hour, minute)}
        onChange={(next) => update(next)}
      />
    </div>
  );
}

/** Saat ve dakika listelerini birlikte yönetir. Paneli ekrandaki boşluğa göre açar. */
function TimePicker({
  labels,
  label,
  hour,
  minute,
  minutes,
  disabled,
  invalid,
  hint,
  isHourDisabled,
  isMinuteDisabled,
  onChange
}: {
  labels: TimeLabels;
  label: string;
  hour: string;
  minute: string;
  minutes: readonly string[];
  disabled: boolean;
  invalid?: boolean;
  /** Kısıt varken panel başlığında gösterilen kısa açıklama ("Başlangıç 06:10"). */
  hint: string | null;
  isHourDisabled: (value: string) => boolean;
  isMinuteDisabled: (value: string) => boolean;
  onChange: (next: { hour?: string; minute?: string }) => void;
}) {
  const base = useId();
  const [open, setOpen] = useState(false);
  const [above, setAbove] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const hourList = useRef<HTMLDivElement>(null);
  const minuteList = useRef<HTMLDivElement>(null);
  const hintId = `${base}-hint`;

  function show() {
    const box = root.current?.getBoundingClientRect();
    const below = box ? window.innerHeight - box.bottom : PANEL_HEIGHT;
    setAbove(box !== undefined && below < PANEL_HEIGHT && box.top - HEADER_SPACE > PANEL_HEIGHT);
    setOpen(true);
  }

  function close(focusTrigger: boolean) {
    setOpen(false);
    if (focusTrigger) trigger.current?.focus({ preventScroll: true });
  }

  useEffect(() => {
    if (open) hourList.current?.focus({ preventScroll: true });
  }, [open]);

  return (
    <div
      ref={root}
      className="relative"
      onBlur={(event) => {
        if (open && !root.current?.contains(event.relatedTarget as Node | null)) setOpen(false);
      }}
    >
      <button
        ref={trigger}
        type="button"
        disabled={disabled}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={open ? `${base}-panel` : undefined}
        aria-label={`${label}, ${labels.time}: ${hour}:${minute}`}
        aria-describedby={disabled ? hintId : undefined}
        onClick={() => (open ? close(false) : show())}
        onKeyDown={(event) => {
          if ((event.key === "ArrowDown" || event.key === "ArrowUp") && !disabled) {
            event.preventDefault();
            show();
          }
        }}
        className={cn(
          "flex min-h-11 w-full items-center gap-2 rounded-xl border bg-background px-3 text-start text-sm transition-colors",
          "hover:border-primary/60 focus-visible:border-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
          "disabled:cursor-not-allowed disabled:opacity-50 disabled:hover:border-control-border",
          open ? "border-primary" : invalid ? "border-primary/70" : "border-control-border"
        )}
      >
        <Icon name="clock" className="size-4 shrink-0 text-text-secondary" />
        <span className="flex-1 font-semibold text-text-primary tabular-nums">
          {hour}
          <span className="px-px text-text-secondary">:</span>
          {minute}
        </span>
        <Icon name="chevron" className={cn("size-4 shrink-0 text-text-secondary transition-transform", open && "rotate-180")} />
      </button>
      {disabled ? (
        <span id={hintId} className="sr-only">
          {labels.needDate}
        </span>
      ) : null}

      {open ? (
        <div
          id={`${base}-panel`}
          role="dialog"
          aria-label={`${label}: ${labels.timeDialog}`}
          className={cn(
            "absolute end-0 z-30 w-64 max-w-[calc(100vw-2rem)] animate-pop-in rounded-2xl border border-border bg-surface p-3 shadow-popover",
            above ? "bottom-full mb-2" : "top-full mt-2"
          )}
          onKeyDown={(event) => {
            if (event.key === "Escape") {
              event.preventDefault();
              event.stopPropagation();
              close(true);
            }
          }}
        >
          <div className="mb-3 flex items-center justify-between gap-2 border-b border-border pb-3">
            <span className="min-w-0">
              <span className="block text-xs font-semibold text-text-secondary">{label}</span>
              {hint ? <span className="mt-0.5 block text-[0.6875rem] text-text-secondary tabular-nums">{hint}</span> : null}
            </span>
            <output aria-live="polite" className="font-display text-2xl leading-none font-bold text-text-primary tabular-nums">
              {hour}
              <span className="text-text-secondary">:</span>
              {minute}
            </output>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <TimeColumn
              listRef={hourList}
              id={`${base}-hour`}
              title={labels.hour}
              values={HOURS}
              value={hour}
              isDisabled={isHourDisabled}
              onPick={(value) => onChange({ hour: value })}
              onNext={() => minuteList.current?.focus({ preventScroll: true })}
            />
            <TimeColumn
              listRef={minuteList}
              id={`${base}-minute`}
              title={labels.minute}
              values={minutes}
              value={minute}
              isDisabled={isMinuteDisabled}
              onPick={(value) => onChange({ minute: value })}
              onPrevious={() => hourList.current?.focus({ preventScroll: true })}
              onNext={() => close(true)}
            />
          </div>
          <div className="mt-3 flex justify-end border-t border-border pt-3">
            <button
              type="button"
              onClick={() => close(true)}
              className="min-h-9 cursor-pointer rounded-full bg-primary px-4 text-sm font-semibold text-primary-foreground transition-colors hover:bg-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              {labels.done}
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}

/**
 * Tek seçimli liste (`listbox`, seçim odağı izler). Oklar değeri değiştirir; Home/End uçlara gider; ← → ve Enter sütunlar
 * arasında geçer (dakikada Enter paneli kapatır). Seçili öğe açılışta listenin ortasına kaydırılır; sayfa kaydırılmaz.
 */
function TimeColumn({
  listRef,
  id,
  title,
  values,
  value,
  isDisabled,
  onPick,
  onNext,
  onPrevious
}: {
  listRef: RefObject<HTMLDivElement | null>;
  id: string;
  title: string;
  values: readonly string[];
  value: string;
  /** Kapalı seçenek tıklanamaz ve klavyede atlanır. */
  isDisabled: (value: string) => boolean;
  onPick: (value: string) => void;
  onNext?: () => void;
  onPrevious?: () => void;
}) {
  const index = Math.max(0, values.indexOf(value));
  const first = useRef(true);

  useEffect(() => {
    const list = listRef.current;
    const option = list?.querySelector<HTMLElement>(`[data-value="${value}"]`);
    if (!list || !option) return;
    const top = option.offsetTop;
    const bottom = top + option.offsetHeight;
    if (first.current) {
      list.scrollTop = top - list.clientHeight / 2 + option.offsetHeight / 2;
      first.current = false;
    } else if (top < list.scrollTop) list.scrollTop = top - 4;
    else if (bottom > list.scrollTop + list.clientHeight) list.scrollTop = bottom - list.clientHeight + 4;
  }, [listRef, value]);

  function onKey(event: KeyboardEvent<HTMLDivElement>) {
    const moves: Record<string, number> = { ArrowDown: index + 1, ArrowUp: index - 1, Home: 0, End: values.length - 1, PageDown: index + 6, PageUp: index - 6 };
    if (event.key in moves) {
      event.preventDefault();
      const target = Math.min(values.length - 1, Math.max(0, moves[event.key]));
      // Hedef kapalıysa önce gidiş yönünde, yoksa geri yönde ilk açık seçenek alınır; açık seçenek yoksa değer değişmez.
      const direction = target >= index ? 1 : -1;
      const ahead = (from: number, step: number) => {
        for (let at = from; at >= 0 && at < values.length; at += step) if (!isDisabled(values[at])) return at;
        return -1;
      };
      const found = ahead(target, direction) >= 0 ? ahead(target, direction) : ahead(target, -direction);
      if (found >= 0 && values[found] !== value) onPick(values[found]);
    } else if (event.key === "ArrowRight" || event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      onNext?.();
    } else if (event.key === "ArrowLeft") {
      event.preventDefault();
      onPrevious?.();
    }
  }

  return (
    <div className="min-w-0">
      <p id={`${id}-title`} className="mb-1.5 text-center text-xs font-semibold text-text-secondary">
        {title}
      </p>
      <div
        ref={listRef}
        role="listbox"
        tabIndex={0}
        aria-labelledby={`${id}-title`}
        aria-activedescendant={`${id}-${value}`}
        onKeyDown={onKey}
        className="relative h-44 overflow-y-auto overscroll-contain rounded-xl border border-border bg-background p-1 [scrollbar-width:thin] focus-visible:border-primary focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-focus"
      >
        {values.map((option) => {
          const selected = option === value;
          const off = isDisabled(option);
          return (
            <div
              key={option}
              id={`${id}-${option}`}
              data-value={option}
              role="option"
              aria-selected={selected}
              aria-disabled={off || undefined}
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => {
                if (!off) onPick(option);
                listRef.current?.focus({ preventScroll: true });
              }}
              className={cn(
                "rounded-lg py-1.5 text-center text-sm tabular-nums transition-colors",
                selected
                  ? "bg-primary font-bold text-primary-foreground"
                  : off
                    ? "cursor-not-allowed text-text-secondary opacity-40"
                    : "cursor-pointer text-text-primary hover:bg-surface-elevated"
              )}
            >
              {option}
            </div>
          );
        })}
      </div>
    </div>
  );
}
