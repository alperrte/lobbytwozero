"use client";

import { useLocale, useTranslations } from "next-intl";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import type { LibraryStatistics } from "../types/library";

const statIcons = { totalGames: "gamepad", favoriteGames: "star", completedGames: "check" } as const satisfies Record<keyof LibraryStatistics, IconName>;

export function LibraryStats({ data }: { data: LibraryStatistics }) {
  const t = useTranslations("Library");
  const locale = useLocale();
  return <dl className="grid grid-cols-3 divide-x divide-border border-y border-border py-5">
    {(["totalGames", "favoriteGames", "completedGames"] as const).map((key) => <div key={key} className="flex min-w-0 items-center gap-3 px-2 first:ps-0 sm:gap-4 sm:px-6">
      <span aria-hidden="true" className="hidden size-11 shrink-0 items-center justify-center rounded-xl bg-surface-elevated text-brand-text sm:inline-flex"><Icon name={statIcons[key]} className="size-5" /></span>
      <div className="min-w-0"><dt className="flex items-center gap-1.5 text-xs text-text-secondary sm:text-sm"><Icon name={statIcons[key]} className="size-4 shrink-0 text-brand-text sm:hidden" aria-hidden="true" />{t(`stats.${key}`)}</dt><dd className="mt-1 font-display text-2xl font-semibold tabular-nums sm:text-3xl">{new Intl.NumberFormat(locale).format(data[key])}</dd></div>
    </div>)}
  </dl>;
}
