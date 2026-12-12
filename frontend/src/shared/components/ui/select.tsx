"use client";

import {
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent
} from "react";
import { createPortal } from "react-dom";
import { CardSnake } from "@/shared/components/ui/card-snake";
import { Icon } from "@/shared/components/ui/icons";
import { ovalControlClass, ovalControlSize } from "@/shared/components/ui/styles";
import { cn } from "@/shared/utils/cn";

export type SelectOption = {
  value: string;
  label: string;
  disabled?: boolean;
  /**
   * İsteğe bağlı grup başlığı. Art arda gelen aynı gruptaki seçenekler listede başlıklı bir `role="group"` altında
   * gösterilir; başlık seçilemez ve klavye gezinmesine girmez. Verilmezse liste eskisi gibi düz çizilir.
   */
  group?: string;
};

export type SelectProps = {
  options: readonly SelectOption[];
  /** Kontrollü kullanım. Verilmezse bileşen `defaultValue` ile kendi durumunu tutar. */
  value?: string;
  defaultValue?: string;
  onChange?: (value: string) => void;
  /** Verilirse seçili değer gizli bir girdide taşınır; `<form>` / `FormData` ile çalışır. */
  name?: string;
  /** `<label htmlFor>` ile eşleşmesi için tetikleyiciye uygulanır. */
  id?: string;
  /** Seçili değer seçeneklerde yoksa tetikleyicide gösterilir. */
  placeholder?: string;
  disabled?: boolean;
  required?: boolean;
  /** `md` 40px (varsayılan), `sm` 36px (yoğun satırlar). Görünüm her zaman LTZ ovalidir. */
  size?: "sm" | "md";
  /** Tetikleyiciye eklenir (genişlik vb.); yüzey/kenarlık sınıflarını ezmek için kullanılmaz. */
  className?: string;
  "aria-label"?: string;
  "aria-labelledby"?: string;
  "aria-describedby"?: string;
  /** Hata durumu; kenarlık `primary` olur ve yardımcı teknolojiye duyurulur. */
  "aria-invalid"?: boolean;
};

type Placement = { container: Element; left: number; top: number; width: number; maxHeight: number; above: boolean };

const GUTTER = 8;
const MAX_LIST_HEIGHT = 288;
const TYPEAHEAD_RESET_MS = 600;

/** Art arda aynı `group` değerini taşıyan seçenekleri tek koşuda toplar; grupsuz seçenekler kendi koşusundadır. */
function groupRuns(options: readonly SelectOption[]): Array<{ group: string | undefined; indexes: number[] }> {
  const runs: Array<{ group: string | undefined; indexes: number[] }> = [];
  options.forEach((option, index) => {
    const last = runs[runs.length - 1];
    if (last && option.group !== undefined && last.group === option.group) last.indexes.push(index);
    else runs.push({ group: option.group, indexes: [index] });
  });
  return runs;
}

/** Tetikleyici sınıfları; `MultiSelect` ile ortak tutulur ki iki bileşen aynı görünsün (LTZ oval yüzey). */
export function selectTriggerClass(size: "sm" | "md"): string {
  return cn(
    ovalControlClass,
    ovalControlSize[size],
    "flex items-center justify-between gap-2 text-start aria-invalid:border-primary"
  );
}

/** Açılır liste paneli ve seçenek satırı; `MultiSelect` ile ortaktır. */
export const selectListClass =
  "z-[100] overflow-y-auto overscroll-contain rounded-xl border border-border bg-surface p-1 text-text-primary shadow-popover animate-pop-in";

/**
 * LTZ'ye özgü açılır liste (tarayıcının yerel `<select>` görünümü yerine). APG "select-only combobox"
 * kalıbıdır: tetikleyici `role="combobox"` düğmesidir, odak hep tetikleyicide kalır ve etkin seçenek
 * `aria-activedescendant` ile duyurulur.
 *
 * Klavye: ↑/↓/Home/End gezinir, Enter/Boşluk seçer, Esc kapatır (odak tetikleyicide kalır; üstteki
 * diyalog Esc'yi görmez), Tab kapatır, harf yazarak seçeneğe atlanır.
 *
 * Liste `position: fixed` ile tetikleyiciye göre konumlanır, yer yoksa yukarı açılır; atası kırpsa bile
 * görünür. Açık bir modal `<dialog>` içindeyse listeyi o dialog içine, değilse `body`'ye bağlar.
 *
 * Görünüm: LTZ oval yüzeyi (`ovalControlClass`); fare üzerine gelince çerçevede bir tur kırmızı iz döner ve
 * durur (`CardSnake trigger="hover"`; klavye odağı tetiklemez). Zemin `--ltz-select-bg` ile özelleştirilebilir.
 * Yalnız semantik tokenlar kullanılır; açık/koyu tema kendiliğinden uyar. Kurallar: `frontend/frontend-layout.md` §3.
 */
export function Select({
  options,
  value,
  defaultValue,
  onChange,
  name,
  id,
  placeholder,
  disabled = false,
  required = false,
  size = "md",
  className,
  "aria-label": ariaLabel,
  "aria-labelledby": ariaLabelledBy,
  "aria-describedby": ariaDescribedBy,
  "aria-invalid": ariaInvalid
}: SelectProps) {
  const autoId = useId();
  const triggerId = id ?? `${autoId}-trigger`;
  const listId = `${autoId}-list`;
  const optionId = (index: number) => `${autoId}-opt-${index}`;

  const controlled = value !== undefined;
  const [inner, setInner] = useState(defaultValue ?? "");
  const current = controlled ? value : inner;
  const selectedIndex = options.findIndex((option) => option.value === current);
  const selected = selectedIndex >= 0 ? options[selectedIndex] : undefined;

  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const [placement, setPlacement] = useState<Placement | null>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const typed = useRef({ text: "", at: 0 });

  const enabled = useMemo(
    () => options.flatMap((option, index) => (option.disabled ? [] : [index])),
    [options]
  );

  const step = useCallback(
    (from: number, direction: 1 | -1) => {
      if (enabled.length === 0) return -1;
      if (direction === 1) return enabled.find((index) => index > from) ?? enabled[0];
      return [...enabled].reverse().find((index) => index < from) ?? enabled[enabled.length - 1];
    },
    [enabled]
  );

  const close = useCallback((restoreFocus: boolean) => {
    setOpen(false);
    setPlacement(null);
    if (restoreFocus) triggerRef.current?.focus();
  }, []);

  const openList = useCallback(
    (at?: number) => {
      if (disabled) return;
      setActive(at ?? (selectedIndex >= 0 && !options[selectedIndex].disabled ? selectedIndex : (enabled[0] ?? -1)));
      setOpen(true);
    },
    [disabled, enabled, options, selectedIndex]
  );

  const choose = useCallback(
    (index: number) => {
      const option = options[index];
      if (!option || option.disabled) return;
      if (!controlled) setInner(option.value);
      if (option.value !== current) onChange?.(option.value);
      close(true);
    },
    [close, controlled, current, onChange, options]
  );

  const measure = useCallback(() => {
    const trigger = triggerRef.current;
    if (!trigger) return;
    const rect = trigger.getBoundingClientRect();
    const below = window.innerHeight - rect.bottom - GUTTER;
    const above = rect.top - GUTTER;
    const flip = below < 160 && above > below;
    const room = flip ? above : below;
    const maxHeight = Math.max(96, Math.min(MAX_LIST_HEIGHT, room - 4));
    const width = Math.max(rect.width, 160);
    const left = Math.min(Math.max(GUTTER, rect.left), Math.max(GUTTER, window.innerWidth - width - GUTTER));
    setPlacement({
      // Modal dialog üst katmanda olduğundan liste onun içine bağlanır.
      container: trigger.closest("dialog") ?? document.body,
      left,
      width,
      maxHeight,
      above: flip,
      top: flip ? rect.top - 4 : rect.bottom + 4
    });
  }, []);

  useLayoutEffect(() => {
    if (open) measure();
  }, [open, measure]);

  // Kontrolsüz kullanımda `form.reset()` yerel select gibi başlangıç değerine döndürür.
  useEffect(() => {
    if (controlled) return;
    const form = triggerRef.current?.closest("form");
    if (!form) return;
    const reset = () => setInner(defaultValue ?? "");
    form.addEventListener("reset", reset);
    return () => form.removeEventListener("reset", reset);
  }, [controlled, defaultValue]);

  useEffect(() => {
    if (!open) return;
    function onPointerDown(event: PointerEvent) {
      const target = event.target as Node;
      if (triggerRef.current?.contains(target) || listRef.current?.contains(target)) return;
      close(false);
    }
    document.addEventListener("pointerdown", onPointerDown);
    window.addEventListener("resize", measure);
    window.addEventListener("scroll", measure, true);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      window.removeEventListener("resize", measure);
      window.removeEventListener("scroll", measure, true);
    };
  }, [open, close, measure]);

  useEffect(() => {
    if (open && active >= 0) {
      document.getElementById(optionId(active))?.scrollIntoView?.({ block: "nearest" });
    }
    // optionId yalnız autoId'ye bağlıdır.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, active, autoId]);

  function typeahead(key: string) {
    const now = Date.now();
    const state = typed.current;
    state.text = now - state.at > TYPEAHEAD_RESET_MS ? key : state.text + key;
    state.at = now;
    const needle = state.text.toLocaleLowerCase();
    // Aynı harf tekrarlanıyorsa sıradaki eşleşmeye geçilir; çok harfli önek etkin satırdan başlayarak aranır.
    const repeated = needle.split("").every((char) => char === needle[0]);
    const pivot = repeated ? active : active - 1;
    const ordered = [...enabled.filter((index) => index > pivot), ...enabled.filter((index) => index <= pivot)];
    const hit = ordered.find((index) => options[index].label.toLocaleLowerCase().startsWith(needle)) ??
      (repeated && needle.length > 1 ? ordered.find((index) => options[index].label.toLocaleLowerCase().startsWith(needle[0])) : undefined);
    if (hit === undefined) return;
    if (open) setActive(hit);
    else openList(hit);
  }

  function onKeyDown(event: ReactKeyboardEvent<HTMLButtonElement>) {
    if (disabled || event.altKey || event.ctrlKey || event.metaKey) return;
    const key = event.key;
    if (!open) {
      if (["ArrowDown", "ArrowUp", "Enter", " "].includes(key)) {
        event.preventDefault();
        openList();
      } else if (key === "Home" || key === "End") {
        event.preventDefault();
        openList(key === "Home" ? enabled[0] : enabled[enabled.length - 1]);
      } else if (key.length === 1) {
        event.preventDefault();
        typeahead(key);
      }
      return;
    }
    if (key === "ArrowDown" || key === "ArrowUp") {
      event.preventDefault();
      setActive((from) => step(from, key === "ArrowDown" ? 1 : -1));
    } else if (key === "Home" || key === "End") {
      event.preventDefault();
      setActive(key === "Home" ? enabled[0] : enabled[enabled.length - 1]);
    } else if (key === "Enter" || key === " ") {
      event.preventDefault();
      if (active >= 0) choose(active);
      else close(true);
    } else if (key === "Escape") {
      // Üstteki diyalog yalnız seçenek listesi kapalıyken Esc ile kapanır.
      event.preventDefault();
      event.nativeEvent.stopPropagation();
      close(true);
    } else if (key === "Tab") {
      close(false);
    } else if (key.length === 1) {
      event.preventDefault();
      typeahead(key);
    }
  }

  return (
    <>
      <button
        ref={triggerRef}
        id={triggerId}
        type="button"
        role="combobox"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        aria-activedescendant={open && active >= 0 ? optionId(active) : undefined}
        aria-label={ariaLabel}
        aria-labelledby={ariaLabelledBy}
        aria-describedby={ariaDescribedBy}
        aria-invalid={ariaInvalid || undefined}
        aria-required={required || undefined}
        disabled={disabled}
        onClick={() => (open ? close(false) : openList())}
        onKeyDown={onKeyDown}
        onBlur={() => {
          if (open) close(false);
        }}
        className={cn(selectTriggerClass(size), className)}
      >
        <span className={cn("min-w-0 flex-1 truncate", !selected && "text-text-secondary")}>
          {selected ? selected.label : (placeholder ?? "")}
        </span>
        <Icon
          name="chevron"
          className={cn("size-4 shrink-0 text-text-secondary transition-transform duration-150", open && "rotate-180")}
        />
        <CardSnake trigger="hover" testId="control-snake" />
      </button>
      {name ? <input type="hidden" name={name} value={current} disabled={disabled} /> : null}
      {open && placement
        ? createPortal(
            <div
              ref={listRef}
              id={listId}
              role="listbox"
              aria-labelledby={ariaLabelledBy}
              aria-label={ariaLabelledBy ? undefined : ariaLabel}
              // Seçenek ve kaydırma çubuğuna basmak tetikleyicinin odağını almasın.
              onMouseDown={(event) => event.preventDefault()}
              style={{
                position: "fixed",
                left: placement.left,
                top: placement.above ? undefined : placement.top,
                bottom: placement.above ? window.innerHeight - placement.top : undefined,
                width: placement.width,
                maxHeight: placement.maxHeight
              }}
              className={selectListClass}
            >
              {groupRuns(options).flatMap((run) => {
                const rows = run.indexes.map((index) => {
                  const option = options[index];
                  return (
                    <div
                      key={option.value}
                      id={optionId(index)}
                      role="option"
                      aria-selected={index === selectedIndex}
                      aria-disabled={option.disabled || undefined}
                      data-value={option.value}
                      data-active={index === active || undefined}
                      onPointerMove={() => !option.disabled && active !== index && setActive(index)}
                      onClick={() => choose(index)}
                      className={cn("flex min-h-9 cursor-pointer items-center justify-between gap-3 px-2.5 py-1.5 text-sm transition-colors duration-100 data-[active]:bg-surface-elevated aria-selected:font-semibold aria-selected:text-brand-text aria-selected:shadow-[inset_2px_0_0_var(--ltz-primary)] aria-disabled:cursor-not-allowed aria-disabled:opacity-50 rounded-lg")}
                    >
                      <span className="min-w-0 flex-1 truncate">{option.label}</span>
                      {index === selectedIndex ? <Icon name="check" className="size-4 shrink-0 text-primary" /> : null}
                    </div>
                  );
                });
                if (run.group === undefined) return rows;
                const headingId = `${autoId}-group-${run.indexes[0]}`;
                return [
                  <div key={headingId} role="group" aria-labelledby={headingId} className="mt-1 border-t border-border pt-1 first:mt-0 first:border-t-0 first:pt-0">
                    <div id={headingId} role="presentation" className="px-2.5 pb-1 pt-1.5 text-xs font-semibold text-text-secondary">
                      {run.group}
                    </div>
                    {rows}
                  </div>
                ];
              })}
            </div>,
            placement.container
          )
        : null}
    </>
  );
}
