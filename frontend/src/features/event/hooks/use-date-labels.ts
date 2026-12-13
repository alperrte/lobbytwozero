"use client";

import { useTranslations } from "next-intl";
import type { DateTimePickerLabels } from "@/shared/components/ui/date-time-picker";

/** Ortak tarih seçicisi etiketleri + Event saat panelinin ek metinleri. */
export type TimeLabels = DateTimePickerLabels & {
  time: string;
  timeDialog: string;
  done: string;
  needDate: string;
  /** Aynı gün bitiş seçilirken panelde başlangıç saatini hatırlatır ("Başlangıç 06:10"). */
  afterStart: (time: string) => string;
};

/** Tarih seçicisi ve Event saat panelinin TR/EN etiketleri (`Event.datePicker`). */
export function useDateLabels(): TimeLabels {
  const t = useTranslations("Event.datePicker");
  return {
    placeholder: t("placeholder"),
    open: t("open"),
    dialog: t("dialog"),
    today: t("today"),
    clear: t("clear"),
    prevMonth: t("prevMonth"),
    nextMonth: t("nextMonth"),
    month: t("month"),
    year: t("year"),
    invalid: t.raw("invalid") as string,
    hour: t("hour"),
    minute: t("minute"),
    time: t("time"),
    timeDialog: t("timeDialog"),
    done: t("done"),
    needDate: t("needDate"),
    afterStart: (time) => t("afterStart", { time })
  };
}
