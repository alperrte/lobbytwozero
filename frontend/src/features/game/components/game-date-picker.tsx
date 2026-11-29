"use client";

import { useTranslations } from "next-intl";
import { DatePicker, type DatePickerProps } from "@/shared/components/ui/date-picker";

export type GameDatePickerProps = Omit<DatePickerProps, "labels">;

/** Oyun özelliği için ortak LTZ tarih seçicisi; metinler `Game` çevirilerinden gelir. */
export function GameDatePicker(props: GameDatePickerProps) {
  const t = useTranslations("Game");
  return <DatePicker {...props} labels={{
    placeholder: t("datePickerPlaceholder"), open: t("datePickerOpen"), dialog: t("datePickerDialog"), today: t("datePickerToday"), clear: t("datePickerClear"),
    prevMonth: t("datePickerPrevMonth"), nextMonth: t("datePickerNextMonth"), month: t("datePickerMonth"), year: t("datePickerYear"),
    invalid: t.raw("datePickerInvalid") as string
  }} />;
}
