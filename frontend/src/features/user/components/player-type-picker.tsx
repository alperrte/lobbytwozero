"use client";

import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { MAX_PLAYER_TYPES, playerTypes, type PlayerType } from "../types/profile.types";

/**
 * Oyuncu tipi seçimi: her tip kısa açıklamalı oval bir kart (`aria-pressed`); seçilende onay işareti görünür. Sunucu en çok
 * `MAX_PLAYER_TYPES` tip kabul eder; sınıra gelince seçilmemişler devre dışı kalır, seçili olanlar her zaman kaldırılabilir.
 */
export function PlayerTypePicker({ value, onChange }: { value: PlayerType[]; onChange: (value: PlayerType[]) => void }) {
  const t = useTranslations("Profile");
  const full = value.length >= MAX_PLAYER_TYPES;

  function toggle(type: PlayerType) {
    if (value.includes(type)) {
      onChange(value.filter((item) => item !== type));
    } else if (!full) {
      onChange([...value, type]);
    }
  }

  return (
    <fieldset className="flex flex-col gap-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <legend className="text-sm font-medium">{t("playerTypes")}</legend>
        <span
          className={cn(
            "rounded-full border px-2.5 py-0.5 text-xs",
            full ? "border-primary/50 text-brand-text" : "border-border text-text-secondary"
          )}
          aria-live="polite"
        >
          {t("picker.count", { count: value.length, max: MAX_PLAYER_TYPES })}
        </span>
      </div>
      <p className="text-xs text-text-secondary">{t("playerTypesHint", { max: MAX_PLAYER_TYPES })}</p>
      <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        {playerTypes.map((type) => {
          const on = value.includes(type);
          return (
            <li key={type}>
              <button
                type="button"
                aria-pressed={on}
                disabled={!on && full}
                onClick={() => toggle(type)}
                className={cn(
                  "flex h-full w-full cursor-pointer items-start gap-3 rounded-2xl border p-3.5 text-start transition-colors duration-150",
                  "focus-visible:outline-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-50",
                  on ? "border-primary bg-primary/10" : "border-border bg-surface-elevated hover:border-control-border"
                )}
              >
                <span className="flex min-w-0 flex-1 flex-col gap-1">
                  <span className={cn("font-display text-sm font-semibold", on && "text-brand-text")}>
                    {t(`playerType.${type}`)}
                  </span>
                  <span className="text-xs text-text-secondary">{t(`playerTypeHint.${type}`)}</span>
                </span>
                <span
                  aria-hidden="true"
                  className={cn(
                    "grid size-5 shrink-0 place-items-center rounded-full border",
                    on ? "border-primary bg-primary text-primary-foreground" : "border-control-border"
                  )}
                >
                  {on ? <Icon name="check" className="size-3.5" /> : null}
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </fieldset>
  );
}
