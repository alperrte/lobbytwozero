"use client";

import { useEffect, useId, useState, type KeyboardEvent } from "react";
import { useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { cn } from "@/shared/utils/cn";
import { searchGames } from "../services/lfp-api";

export type ComboboxGame = { gameId: string; title: string; coverUrl?: string | null };

type GameComboboxProps = {
  labelledBy: string;
  onPick: (game: ComboboxGame) => void;
  id?: string;
  placeholder?: string;
  describedBy?: string;
  invalid?: boolean;
  autoFocus?: boolean;
  /** Seçim yapmadan alandan çıkılınca ya da Esc ile (ör. "Değiştir"den vazgeçme). */
  onCancel?: () => void;
};

const MIN_LETTERS = 2;
const DEBOUNCE_MS = 300;

type Result = { query: string; games: ComboboxGame[]; failed: boolean };

/** Oyun arama alanı: yazdıkça, en az iki harften sonra, altında oyun adları açılır. Yalnız ilk 8 eşleşme istenir. */
export function GameCombobox({ labelledBy, onPick, id, placeholder, describedBy, invalid, autoFocus, onCancel }: Readonly<GameComboboxProps>) {
  const t = useTranslations("Lfp.gameSearch");
  const listId = useId();
  const [draft, setDraft] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const [result, setResult] = useState<Result | null>(null);
  const query = draft.trim();
  const searchable = query.length >= MIN_LETTERS;

  useEffect(() => {
    if (!searchable) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      searchGames(query, controller.signal).then(
        (page) => setResult({ query, games: page.items.map((item) => item.game), failed: false }),
        () => {
          if (!controller.signal.aborted) setResult({ query, games: [], failed: true });
        }
      );
    }, DEBOUNCE_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, searchable]);

  const current = searchable && result?.query === query ? result : null;
  const games = current?.games ?? [];
  const status = !searchable ? t("short") : !current ? t("loading") : current.failed ? t("error") : games.length === 0 ? t("empty") : null;

  function pick(game: ComboboxGame) {
    setDraft("");
    setOpen(false);
    onPick(game);
  }

  function onKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      event.preventDefault();
      setOpen(false);
      onCancel?.();
    } else if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      setOpen(true);
      if (games.length) setActive((index) => (index + (event.key === "ArrowDown" ? 1 : games.length - 1)) % games.length);
    } else if (event.key === "Enter") {
      event.preventDefault();
      if (open && games[active]) pick(games[active]);
    }
  }

  return (
    <div className="relative">
      <SearchField
        id={id}
        label={t("placeholder")}
        role="combobox"
        autoFocus={autoFocus}
        aria-labelledby={labelledBy}
        aria-describedby={describedBy}
        aria-invalid={invalid ? true : undefined}
        aria-expanded={open}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={open && games[active] ? `${listId}-${active}` : undefined}
        value={draft}
        maxLength={128}
        placeholder={placeholder ?? t("placeholder")}
        onChange={(event) => {
          setDraft(event.target.value);
          setActive(0);
          setOpen(true);
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => {
          setOpen(false);
          onCancel?.();
        }}
        onKeyDown={onKey}
      />
      {open && query ? (
        // Listede tıklama ve kaydırma, alanın odağı kaybolmadan işlensin.
        <div onMouseDown={(event) => event.preventDefault()} className="absolute inset-x-0 top-full z-30 mt-1.5 max-h-72 overflow-y-auto rounded-xl border border-border bg-surface p-1 shadow-popover">
          {status ? <p role="status" className="px-3 py-2 text-sm text-text-secondary">{status}</p> : null}
          <ul id={listId} role="listbox" aria-labelledby={labelledBy}>
            {games.map((game, index) => (
              <li
                key={game.gameId}
                id={`${listId}-${index}`}
                role="option"
                aria-selected={index === active}
                onClick={() => pick(game)}
                onMouseEnter={() => setActive(index)}
                className={cn("cursor-pointer rounded-lg px-3 py-2 text-sm [overflow-wrap:anywhere]", index === active && "bg-surface-elevated")}
              >
                {game.title}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}
