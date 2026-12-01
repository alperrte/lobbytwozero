"use client";

import { useMemo, useState } from "react";
import { DatePicker, type DatePickerLabels } from "./date-picker";
import { Select } from "./select";

export type DateTimePickerLabels = DatePickerLabels & { hour: string; minute: string };

export type DateTimePickerProps = {
  labels: DateTimePickerLabels;
  id: string;
  /** Verilirse form gönderiminde yerel `yyyy-mm-ddTHH:mm` değeri bu adla gider (gizli alan); boşsa tarih seçilmemiştir. */
  name?: string;
  /** Yerel `yyyy-mm-ddTHH:mm` ya da boş. */
  defaultValue?: string;
  onValueChange?: (local: string) => void;
  /** Yalnız tarih seçildiğinde kullanılan saat (`HH:mm`). */
  defaultTime?: string;
  min?: string;
  max?: string;
  disabled?: boolean;
  invalid?: boolean;
  describedBy?: string;
};

const pad = (value: number) => String(value).padStart(2, "0");
const hours = Array.from({ length: 24 }, (_, hour) => pad(hour));
const baseMinutes = Array.from({ length: 12 }, (_, step) => pad(step * 5));

function split(value: string, fallback: string): { date: string; hour: string; minute: string } {
  const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})/.exec(value);
  if (match) return { date: match[1], hour: match[2], minute: match[3] };
  const [hour = "23", minute = "59"] = fallback.split(":");
  return { date: "", hour, minute };
}

/**
 * LTZ ortak tarih + saat seçici: {@link DatePicker} takvimi ile saat/dakika açılır listeleri.
 * Yerel `input[type=datetime-local]` kullanılmaz. Tarih temizlenince değer boş olur; saat tek başına değer üretmez.
 */
export function DateTimePicker({ labels, id, name, defaultValue = "", onValueChange, defaultTime = "23:59", min, max, disabled, invalid, describedBy }: DateTimePickerProps) {
  const [state, setState] = useState(() => split(defaultValue, defaultTime));
  const minutes = useMemo(() => (baseMinutes.includes(state.minute) ? baseMinutes : [...baseMinutes, state.minute].sort()), [state.minute]);
  const local = state.date ? `${state.date}T${state.hour}:${state.minute}` : "";

  function update(next: Partial<typeof state>) {
    const merged = { ...state, ...next };
    setState(merged);
    onValueChange?.(merged.date ? `${merged.date}T${merged.hour}:${merged.minute}` : "");
  }

  return <div className="flex min-w-0 flex-wrap items-start gap-2">
    <div className="min-w-0 flex-1 basis-44">
      <DatePicker labels={labels} id={id} value={state.date} onValueChange={(date) => update({ date })} min={min} max={max} disabled={disabled} invalid={invalid} describedBy={describedBy} className="rounded-xl bg-background" />
    </div>
    <div className="w-20 shrink-0"><Select aria-label={labels.hour} value={state.hour} onChange={(hour) => update({ hour })} options={hours.map((value) => ({ value, label: value }))} disabled={disabled || state.date === ""} className="min-h-11" /></div>
    <span aria-hidden="true" className="flex h-11 items-center text-text-secondary">:</span>
    <div className="w-20 shrink-0"><Select aria-label={labels.minute} value={state.minute} onChange={(minute) => update({ minute })} options={minutes.map((value) => ({ value, label: value }))} disabled={disabled || state.date === ""} className="min-h-11" /></div>
    {name ? <input type="hidden" name={name} value={local} /> : null}
  </div>;
}
