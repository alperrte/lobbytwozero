"use client";

import { useId, useMemo, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { cn } from "@/shared/utils/cn";

/** Seçicideki bir seçenek; `group` verilirse seçenek o grubun başlığı altında listelenir. */
export type PickerOption = { code: string; label: string; group?: string };
/** Seçenek grubu: kimlik ve görünen başlık. */
export type PickerGroup = { id: string; label: string };

/**
 * Çoklu seçim: seçilenler üstte kaldırılabilir çipler, altında aranabilir seçenek satırları (`aria-pressed`). En çok `max`
 * seçilir; sınıra gelince seçilmemişler devre dışı kalır. Katalogda olmayan (eski, serbest yazılmış) kodlar seçili çip olarak
 * görünür ve kaldırılabilir; kayıt sırasında yine geçerli kod biçimindedirler.
 */
export function OptionPicker({
  label,
  hint,
  options,
  groups,
  value,
  onChange,
  max
}: {
  label: string;
  hint: string;
  options: readonly PickerOption[];
  groups?: readonly PickerGroup[];
  value: string[];
  onChange: (value: string[]) => void;
  max: number;
}) {
  const t = useTranslations("Profile.picker");
  const locale = useLocale();
  const searchId = useId();
  const [query, setQuery] = useState("");
  const full = value.length >= max;

  const byCode = useMemo(() => new Map(options.map((option) => [option.code, option])), [options]);
  const visible = useMemo(() => {
    const needle = query.trim().toLocaleLowerCase(locale);
    const matches =
      needle === ""
        ? [...options]
        : options.filter(
            (option) => option.label.toLocaleLowerCase(locale).includes(needle) || option.code.includes(needle)
          );
    const collator = new Intl.Collator(locale);
    return groups ? matches : matches.sort((a, b) => collator.compare(a.label, b.label));
  }, [options, groups, query, locale]);

  function toggle(code: string) {
    if (value.includes(code)) {
      onChange(value.filter((item) => item !== code));
    } else if (!full) {
      onChange([...value, code]);
    }
  }

  const sections: Array<{ id: string; label: string | null; items: PickerOption[] }> = groups
    ? groups
        .map((group) => ({ id: group.id, label: group.label, items: visible.filter((option) => option.group === group.id) }))
        .filter((section) => section.items.length > 0)
    : [{ id: "all", label: null, items: visible }];

  return (
    <fieldset className="flex flex-col gap-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <legend className="text-sm font-medium">{label}</legend>
        <span
          className={cn(
            "rounded-full border px-2.5 py-0.5 text-xs",
            full ? "border-primary/50 text-brand-text" : "border-border text-text-secondary"
          )}
          aria-live="polite"
        >
          {t("count", { count: value.length, max })}
        </span>
      </div>
      <p className="text-xs text-text-secondary">{hint}</p>

      {value.length > 0 ? (
        <ul className="flex flex-wrap gap-2" aria-label={t("selected")}>
          {value.map((code) => {
            const option = byCode.get(code);
            return (
              <li key={code}>
                <button
                  type="button"
                  onClick={() => toggle(code)}
                  aria-label={t("remove", { name: option?.label ?? code })}
                  className="inline-flex min-h-8 items-center gap-1.5 rounded-full border border-primary bg-primary/15 ps-3 pe-2 text-sm text-brand-text"
                >
                  {option?.label ?? code}
                  <span aria-hidden="true" className="text-base leading-none">
                    ×
                  </span>
                </button>
              </li>
            );
          })}
        </ul>
      ) : null}

      <SearchField
        id={searchId}
        className="w-full max-w-sm"
        label={t("search")}
        value={query}
        onChange={(event) => setQuery(event.target.value)}
        placeholder={t("search")}
      />

      {visible.length === 0 ? (
        <p className="rounded-2xl border border-border bg-surface-elevated/50 p-4 text-sm text-text-secondary">{t("empty")}</p>
      ) : groups ? (
        // Gruplar (mağaza, PC, konsol …) ayrı oval kutulardır; seçenekler kutu içinde alt alta dizilir.
        <div className="grid items-start gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {sections.map((section) => (
            <div key={section.id} className="flex flex-col gap-2 rounded-2xl border border-border bg-surface-elevated/50 p-3">
              <p className="px-1 text-xs font-semibold uppercase tracking-wide text-text-secondary">{section.label}</p>
              <ul className="flex flex-col gap-1">
                {section.items.map((option) => (
                  <li key={option.code}>
                    <OptionRow option={option} on={value.includes(option.code)} full={full} onToggle={toggle} />
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      ) : (
        // Grupsuz uzun liste (türler) sütunlara bölünür ve her sütun yukarıdan aşağı okunur; iç kaydırma çubuğu yoktur.
        sections.map((section) => (
          <ul
            key={section.id}
            className="columns-1 gap-x-3 rounded-2xl border border-border bg-surface-elevated/50 p-3 sm:columns-2 lg:columns-3 2xl:columns-4"
          >
            {section.items.map((option) => (
              <li key={option.code} className="mb-1 break-inside-avoid">
                <OptionRow option={option} on={value.includes(option.code)} full={full} onToggle={toggle} />
              </li>
            ))}
          </ul>
        ))
      )}
    </fieldset>
  );
}

/** Tek seçenek satırı: ad ve sağda seçim işareti. Sınır doluyken seçilmemiş satır devre dışıdır. */
function OptionRow({
  option,
  on,
  full,
  onToggle
}: {
  option: PickerOption;
  on: boolean;
  full: boolean;
  onToggle: (code: string) => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={on}
      disabled={!on && full}
      onClick={() => onToggle(option.code)}
      className={cn(
        "flex min-h-10 w-full cursor-pointer items-center justify-between gap-3 rounded-xl px-3 text-start text-sm transition-colors duration-150",
        "focus-visible:outline-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-50",
        on ? "bg-primary/10 font-medium text-brand-text ring-1 ring-inset ring-primary/50" : "text-text-primary hover:bg-surface"
      )}
    >
      <span className="min-w-0 truncate">{option.label}</span>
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
  );
}
