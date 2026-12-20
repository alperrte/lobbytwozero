"use client";

import { useMemo, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Select, type SelectOption } from "@/shared/components/ui/select";
import { cn } from "@/shared/utils/cn";

/** En yaşlı seçilebilir doğum yılı: bugünden bu kadar yıl geri. */
const MAX_AGE_YEARS = 100;
/** Yaş doğrulamasının alt sınırı (18+). */
const ADULT_AGE = 18;

/** Artık yıl: yıl seçilmeden de 29 Şubat gösterilebilsin diye gün sayısı bu yıla göre hesaplanır. */
const LEAP_REFERENCE_YEAR = 2000;

/** Ay listesinin uzunluğu. */
const MONTHS_IN_YEAR = 12;

/** Ay seçilmeden önce gün listesinde gösterilen gün sayısı. */
const MAX_DAYS_IN_MONTH = 31;

/** Gün/ay/yıl seçimleri; seçilmeyen alan boş metindir. */
type Parts = { day: string; month: string; year: string };

/** Hiçbir alan seçilmemiş başlangıç durumu. */
const EMPTY: Parts = { day: "", month: "", year: "" };

/** Verilen ayın gün sayısı (ay 1–12). */
function daysIn(year: number, month: number): number {
  // Ay 1–12; yıl bilinmiyorsa artık yıl varsayılır ki 29 Şubat seçilebilsin.
  return new Date(Date.UTC(Number.isFinite(year) ? year : LEAP_REFERENCE_YEAR, month, 0)).getUTCDate();
}

/** Seçilen tarihe göre tam yaş (yerel bugün ile). */
export function ageOn(today: Date, year: number, month: number, day: number): number {
  let age = today.getFullYear() - year;
  const beforeBirthday = today.getMonth() + 1 < month || (today.getMonth() + 1 === month && today.getDate() < day);
  if (beforeBirthday) age -= 1;
  return age;
}

/** Üç parça tamsa ve geçmişteyse `YYYY-MM-DD`, değilse boş metin. */
export function toIsoDate(parts: Parts, today: Date): string {
  if (parts.day === "" || parts.month === "" || parts.year === "") return "";
  const year = Number(parts.year);
  const month = Number(parts.month);
  const day = Number(parts.day);
  if (day > daysIn(year, month)) return "";
  const date = new Date(year, month - 1, day);
  if (date.getTime() > today.getTime()) return "";
  return `${parts.year}-${parts.month.padStart(2, "0")}-${parts.day.padStart(2, "0")}`;
}

/**
 * Doğum tarihi seçici: tarayıcının yerel tarih kutusu yerine site görünümündeki üç `Select` (gün, ay, yıl). Ay adları dile göre
 * yazılır, gün listesi seçilen aya/yıla göre daralır (31 Nisan seçilemez). Tarih tamamlanınca yalnız yerel bir ipucu gösterilir
 * (18 yaş üstü/altı); karar sunucudadır. Değer yalnız bileşen durumunda tutulur, hiçbir yere yazılmaz.
 */
export function BirthDateField({
  id,
  onChange,
  describedBy,
  disabled
}: {
  /** Grup kimliği; `legend` ve ipucu bağlantısı buna göre kurulur. */
  id: string;
  /** Tam ve geçerli tarih için `YYYY-MM-DD`, eksik/geçersizse boş metin. */
  onChange: (value: string) => void;
  describedBy?: string;
  disabled?: boolean;
}) {
  const t = useTranslations("AccountSettings.age");
  const locale = useLocale();
  const [parts, setParts] = useState<Parts>(EMPTY);
  const today = useMemo(() => new Date(), []);
  const currentYear = today.getFullYear();

  const monthOptions = useMemo<SelectOption[]>(() => {
    const format = new Intl.DateTimeFormat(locale, { month: "long", timeZone: "UTC" });
    return Array.from({ length: MONTHS_IN_YEAR }, (_, index) => ({
      value: String(index + 1),
      label: format.format(new Date(Date.UTC(LEAP_REFERENCE_YEAR, index, 1)))
    }));
  }, [locale]);

  const yearOptions = useMemo<SelectOption[]>(
    () =>
      Array.from({ length: MAX_AGE_YEARS + 1 }, (_, index) => {
        const year = String(currentYear - index);
        return { value: year, label: year };
      }),
    [currentYear]
  );

  const dayCount = parts.month === "" ? MAX_DAYS_IN_MONTH : daysIn(Number(parts.year), Number(parts.month));
  const dayOptions = useMemo<SelectOption[]>(
    () => Array.from({ length: dayCount }, (_, index) => ({ value: String(index + 1), label: String(index + 1) })),
    [dayCount]
  );

  function update(next: Partial<Parts>) {
    const merged = { ...parts, ...next };
    // Ay/yıl değişince gün artık o ayda yoksa (ör. 31 → Şubat) gün seçimi kaldırılır.
    if (merged.day !== "" && merged.month !== "" && Number(merged.day) > daysIn(Number(merged.year), Number(merged.month))) {
      merged.day = "";
    }
    setParts(merged);
    onChange(toIsoDate(merged, today));
  }

  const iso = toIsoDate(parts, today);
  const age = iso === "" ? null : ageOn(today, Number(parts.year), Number(parts.month), Number(parts.day));
  const legendId = `${id}-legend`;

  return (
    <fieldset
      id={id}
      aria-labelledby={legendId}
      aria-describedby={describedBy}
      disabled={disabled}
      className="flex flex-col gap-3 rounded-panel border border-border bg-surface-elevated/40 p-4"
    >
      <legend id={legendId} className="sr-only">
        {t("birthDate")}
      </legend>
      <div aria-hidden="true" className="flex items-center gap-2 text-sm font-medium text-text-primary">
        <Icon name="calendar" className="size-4 text-brand-text" />
        {t("birthDate")}
      </div>
      <div className="grid grid-cols-[minmax(0,5.5rem)_minmax(0,1fr)_minmax(0,7rem)] gap-2 sm:max-w-md">
        <Select
          aria-label={t("day")}
          placeholder={t("day")}
          options={dayOptions}
          value={parts.day}
          onChange={(day) => update({ day })}
          disabled={disabled}
        />
        <Select
          aria-label={t("month")}
          placeholder={t("month")}
          options={monthOptions}
          value={parts.month}
          onChange={(month) => update({ month })}
          disabled={disabled}
        />
        <Select
          aria-label={t("year")}
          placeholder={t("year")}
          options={yearOptions}
          value={parts.year}
          onChange={(year) => update({ year })}
          disabled={disabled}
        />
      </div>
      <p aria-live="polite" className="min-h-5 text-sm">
        {age === null ? null : (
          <span className={cn("inline-flex items-center gap-1.5", age >= ADULT_AGE ? "text-success" : "text-warning")}>
            <Icon name={age >= ADULT_AGE ? "check" : "info"} className="size-4" />
            {age >= ADULT_AGE ? t("adultHint") : t("minorHint")}
          </span>
        )}
      </p>
    </fieldset>
  );
}
