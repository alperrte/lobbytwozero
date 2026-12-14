"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";

/** Ortada sayfalama: Önceki, yazılabilir sayfa numarası ve Sonraki. Gidilecek sayfa yoksa düğme kapalıdır. */
export function ListingPager({ page, pageCount, onChange }: Readonly<{ page: number; pageCount: number; onChange: (page: number) => void }>) {
  const t = useTranslations("Lfp.pager");
  const [draft, setDraft] = useState(String(page));
  const [shownFor, setShownFor] = useState(page);
  if (shownFor !== page) {
    setShownFor(page);
    setDraft(String(page));
  }

  function commit() {
    const wanted = Number.parseInt(draft, 10);
    const next = Number.isNaN(wanted) ? page : Math.min(pageCount, Math.max(1, wanted));
    setDraft(String(next));
    if (next !== page) onChange(next);
  }

  return (
    <nav aria-label={t("label")} className="flex flex-wrap items-center justify-center gap-3">
      <button type="button" onClick={() => onChange(page - 1)} disabled={page <= 1} className={buttonClass("secondary")}>
        <Icon name="chevron" className="size-4 rotate-90" />
        {t("previous")}
      </button>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          commit();
        }}
        className="flex items-center gap-2 text-sm text-text-secondary"
      >
        <input
          aria-label={t("page")}
          inputMode="numeric"
          value={draft}
          onChange={(event) => setDraft(event.target.value.replace(/\D/g, "").slice(0, 5))}
          onBlur={commit}
          className="h-10 w-14 rounded-control border border-border bg-surface-elevated text-center text-sm font-semibold tabular-nums text-text-primary hover:border-primary/60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
        />
        <span aria-hidden="true">/</span>
        <span className="flex h-10 min-w-14 items-center justify-center rounded-control border border-border bg-surface-elevated px-3 font-semibold tabular-nums text-text-primary">{pageCount}</span>
      </form>
      <button type="button" onClick={() => onChange(page + 1)} disabled={page >= pageCount} className={buttonClass("secondary")}>
        {t("next")}
        <Icon name="chevron" className="size-4 -rotate-90" />
      </button>
    </nav>
  );
}
