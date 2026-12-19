"use client";

import { useTranslations } from "next-intl";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import type { FeedbackEntry } from "../../hooks/use-item-feedback";
import type { FeedbackValue } from "../../types/recommendation";

const options: { value: FeedbackValue; icon: IconName }[] = [
  { value: "LIKE", icon: "check" },
  { value: "NOT_INTERESTED", icon: "eyeOff" }
];

/**
 * Beğen / İlgilenmiyorum. Seçili değer `aria-pressed` ile duyurulur; istek sürerken iki düğme de pasiftir
 * (çift gönderim yok). Backend geri bildirimi silmeyi desteklemediğinden seçili düğmeye tekrar basmak bir şey yapmaz.
 */
export function FeedbackActions({ gameTitle, entry, pending, onSelect }: { gameTitle: string; entry: FeedbackEntry; pending: boolean; onSelect: (value: FeedbackValue) => void }) {
  const t = useTranslations("Recommendation.feedback");
  return <div role="group" aria-label={t("groupLabel", { game: gameTitle })} aria-busy={pending} className="flex flex-wrap gap-2">
    {options.map((option) => {
      const selected = entry.value === option.value;
      return <button
        key={option.value}
        type="button"
        aria-pressed={selected}
        disabled={pending}
        onClick={() => onSelect(option.value)}
        // Seçili hâl dolgulu (primary), seçilmemiş yüzey düğmesi: renk dışında aria-pressed da durumu bildirir.
        // Düğmeler metne göre genişler; iki düğme sığmayan dar kartta (320px) metni kesmek yerine alt satıra geçer.
        className={ovalButtonClass({ variant: selected ? "primary" : "secondary", size: "compact", className: "grow" })}
      >
        <Icon name={option.icon} className="size-4 shrink-0" />
        <span className="whitespace-nowrap">{t(option.value)}</span>
      </button>;
    })}
  </div>;
}
