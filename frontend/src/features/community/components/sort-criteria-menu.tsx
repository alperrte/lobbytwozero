"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { Checkbox } from "@/shared/components/ui/checkbox";
import { Icon } from "@/shared/components/ui/icons";
import { usePopover } from "@/shared/hooks/use-popover";
import { cn } from "@/shared/utils/cn";
import type { PostSort } from "../types/community.types";
import { buttonClass, primaryButtonClass } from "./community-ui";

/**
 * Menüdeki sıralama ölçütleri (sıra sabit). Dördünü de sunucu sıralar: zaman yönü (En yeni / En eski), yukarı oy sayısı ve
 * görünür yeniden paylaşım sayısı. Yüklenmiş kayıtlar istemcide sıralanmaz.
 */
const CRITERIA = ["NEWEST", "OLDEST", "MOST_LIKED", "MOST_REPOSTED"] as const satisfies readonly PostSort[];

/** Hiç ölçüt seçilmediğinde uygulanan varsayılan sıralama. */
const DEFAULT: PostSort[] = ["NEWEST"];
/** Birlikte seçilemeyen zıt yönler. */
const OPPOSITE: Partial<Record<PostSort, PostSort>> = { NEWEST: "OLDEST", OLDEST: "NEWEST" };
/** İki ölçüt listesi aynı ölçütleri aynı sırada mı içeriyor? */
const same = (a: readonly PostSort[], b: readonly PostSort[]) => a.length === b.length && a.every((key, index) => key === b[index]);
/** Boş seçim "En yeni" demektir. */
const effective = (keys: readonly PostSort[]) => (keys.length > 0 ? [...keys] : DEFAULT);

/**
 * "Filtrele" çoklu seçim menüsü. Tetikleyici DAİMA "Filtrele" yazar (seçim başlığın yerine geçmez); seçim sayısı küçük bir
 * rozetle gösterilir. Menüde her ölçütün yanında onay kutusu vardır, seçim menüyü kapatmaz; seçili ölçüte tekrar basmak seçimi
 * kaldırır. Seçim SIRASI önceliktir ve küçük sıra numaralarıyla gösterilir: ilk seçilen ana sıralama, sonrakiler eşitlikte sırayla
 * kullanılan ikincil ölçütlerdir. "En yeni" ve "En eski" zıt yönlerdir ve birlikte seçilemez: birini seçmek diğerinin yerini
 * (aynı sırada) alır. "Uygula" bütün seçimi birlikte uygular (menü kapanır, seçim korunur); "Temizle" tüm seçimleri ve sıra
 * numaralarını sıfırlar (seçim yokken sıralama En yeni'dir) ve uygular.
 *
 * Ölçütler öncelik sırasıyla sunucuya gider (`onApply`); zaman yönü seçilmezse sunucu eşitlikte en yeniyi önce getirir. Liste ve
 * sayfalama bu sıralamayla baştan yüklenir.
 */
export function SortCriteriaMenu({ value, onApply }: { value: PostSort[]; onApply: (keys: PostSort[]) => void }) {
  const t = useTranslations("Community.filters");
  const id = useId();
  const { open, setOpen, close, rootRef, triggerRef } = usePopover();
  // `applied` sunucuya gitmiş seçimdir, `draft` menü açıkken düzenlenen taslaktır ("Uygula"ya kadar sıralama değişmez).
  const [applied, setApplied] = useState<PostSort[]>(value);
  const [draft, setDraft] = useState<PostSort[]>(value);

  // Dışarıdan değişen sıralama (ör. adres/durum sıfırlama) menüdeki uygulanmış seçime yansır.
  if (!same(effective(applied), value)) {
    setApplied(value);
    setDraft(value);
  }

  const changed = !same(effective(applied), DEFAULT);

  function toggleOpen() {
    if (!open) setDraft(applied);
    setOpen(!open);
  }

  function toggle(criterion: PostSort) {
    setDraft((current) => {
      if (current.includes(criterion)) return current.filter((item) => item !== criterion);
      const opposite = OPPOSITE[criterion];
      // Zıt yön seçiliyse yerini alır (öncelik sırası korunur); ikisi birlikte asla gönderilmez.
      return opposite && current.includes(opposite)
        ? current.map((item) => (item === opposite ? criterion : item))
        : [...current, criterion];
    });
  }

  function apply(next: PostSort[]) {
    setApplied(next);
    setDraft(next);
    onApply(effective(next));
    close(true);
  }

  function clear() {
    setApplied([]);
    setDraft([]);
    onApply(DEFAULT);
    close(true);
  }

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        className={cn(buttonClass, "w-full justify-between gap-2 sm:w-auto")}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={`${id}-panel`}
        onClick={toggleOpen}
      >
        <span>{t("sortFilter")}</span>
        {changed ? (
          <span className="rounded-full bg-primary px-1.5 text-[11px] font-semibold leading-5 text-primary-foreground">
            <span aria-hidden="true">{applied.length}</span>
            <span className="sr-only">{t("criteriaCount", { count: applied.length })}</span>
          </span>
        ) : null}
        <Icon name="chevron" className={cn("size-4 shrink-0 text-text-secondary transition-transform duration-150", open && "rotate-180")} />
      </button>

      {open ? (
        <div
          id={`${id}-panel`}
          role="group"
          aria-label={t("sortFilter")}
          // Panel odaklanabilirdir (tabIndex -1): etiket/boşluk gibi odaklanamayan yere basınca odak <main>'e kaçmaz; aksi halde
          // `usePopover` odak dışarı çıktı sanıp menüyü kapatır ve çoklu seçim ikinci tıklamada bozulur.
          tabIndex={-1}
          className="absolute start-0 top-full z-30 mt-1 w-[min(21rem,calc(100vw-3rem))] rounded-panel border border-border bg-surface p-3 shadow-popover focus:outline-none sm:start-auto sm:end-0"
        >
          <ul className="space-y-1">
            {CRITERIA.map((criterion) => {
              const position = draft.indexOf(criterion);
              return (
                <li key={criterion} className="flex min-h-11 items-center gap-2 rounded-control px-1">
                  <Checkbox
                    className="min-w-0 flex-1"
                    label={t(`sort.${criterion}`)}
                    checked={position >= 0}
                    onChange={() => toggle(criterion)}
                  />
                  {position >= 0 ? (
                    <span
                      className={cn(
                        "inline-flex size-6 shrink-0 items-center justify-center rounded-full border text-xs font-semibold tabular-nums",
                        position === 0 ? "border-primary bg-primary text-primary-foreground" : "border-control-border text-text-secondary"
                      )}
                    >
                      <span aria-hidden="true">{position + 1}</span>
                      <span className="sr-only">{t("criteriaOrder", { number: position + 1 })}</span>
                    </span>
                  ) : null}
                </li>
              );
            })}
          </ul>
          <p className="mt-2 px-1 text-xs leading-5 text-text-secondary">{t("criteriaHint")}</p>
          <div className="mt-3 flex justify-end gap-2">
            <button type="button" className={buttonClass} onClick={clear}>
              {t("clearCriteria")}
            </button>
            <button type="button" className={primaryButtonClass} onClick={() => apply(draft)}>
              {t("applyCriteria")}
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}
