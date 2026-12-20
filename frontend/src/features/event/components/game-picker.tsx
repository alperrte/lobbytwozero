"use client";

import { useEffect, useId, useState } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { cn } from "@/shared/utils/cn";
import { useGames, type Lookup } from "../hooks/use-directory";
import { searchGames } from "../services/event-api";
import { isAbort } from "../services/event-errors";
import type { GameCard } from "../types/event.types";

const SEARCH_DELAY_MS = 300;

type SearchResult = { q: string; items: GameCard[]; failed: boolean };

/**
 * Başarılı aramaların sonuçları sayfa oturumu boyunca bellekte tutulur (kalıcı değil): aynı metin yeniden yazıldığında
 * Game Service'e ikinci kez gidilmez. Anahtar büyük/küçük harften bağımsızdır; boyut sınırlıdır, en eski kayıt düşer.
 */
const SEARCH_CACHE_MAX = 50;
const searchCache = new Map<string, GameCard[]>();
const cacheKey = (text: string) => text.toLocaleLowerCase();
/** Sorgu yeniden kaydedilirse onu en sona taşır. Sınır aşılırsa en eski girdiyi çıkarır. */
function remember(text: string, items: GameCard[]) {
  const key = cacheKey(text);
  searchCache.delete(key);
  searchCache.set(key, items);
  if (searchCache.size > SEARCH_CACHE_MAX) searchCache.delete(searchCache.keys().next().value as string);
}

/**
 * Oyun seçici: Game yerel katalog araması (`/games/search`, anonim, 300 ms gecikmeli, en çok 8 sonuç). Alan boşken istek
 * gönderilmez; yazı değişince bekleyen istek iptal edilir ve yalnız güncel metnin sonucu gösterilir. Seçim yalnız kimliği taşır;
 * içerik kaydedilirken event-service oyunu Game Service'te doğrular (değilse 422). Sonuç listesi alanın altında açılır ve
 * Escape ile kapanır; seçili oyun adıyla gösterilir ve tek düğmeyle kaldırılır. Seçili oyunu üst bileşen zaten çözüyorsa
 * `selected` ile verir; böylece aynı oyun kartı iki kez istenmez.
 */
export function GamePicker({
  label,
  value,
  onChange,
  selected: given,
  disabled = false,
  size = "md",
  showLabel = true,
  className
}: {
  label: string;
  value: string;
  onChange: (gameId: string) => void;
  selected?: Lookup<GameCard>;
  disabled?: boolean;
  size?: "sm" | "md";
  showLabel?: boolean;
  className?: string;
}) {
  const t = useTranslations("Event.game");
  const id = useId();
  const lookup = useGames([value && !given ? value : null]);
  const selected = value ? (given ?? lookup(value)) : null;
  const [query, setQuery] = useState("");
  const [result, setResult] = useState<SearchResult>();
  const trimmed = query.trim();
  const cached = trimmed ? searchCache.get(cacheKey(trimmed)) : undefined;

  useEffect(() => {
    if (!trimmed || searchCache.has(cacheKey(trimmed))) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      searchGames(trimmed, controller.signal).then(
        (items) => {
          remember(trimmed, items);
          setResult({ q: trimmed, items, failed: false });
        },
        (error: unknown) => {
          if (!isAbort(error)) setResult({ q: trimmed, items: [], failed: true });
        }
      );
    }, SEARCH_DELAY_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [trimmed]);

  const shown = cached ? { q: trimmed, items: cached, failed: false } : result && result.q === trimmed ? result : undefined;

  if (value) {
    const name = selected?.state === "found" ? selected.value.title : selected?.state === "loading" ? t("loading") : t("selected");
    return (
      <div className={className}>
        {showLabel ? <span className="mb-1.5 block text-sm font-medium text-text-primary">{label}</span> : null}
        <div className={cn("flex items-center justify-between gap-2 rounded-xl border border-control-border bg-surface-elevated ps-3", size === "sm" ? "h-9" : "h-10")}>
          <span className="flex min-w-0 items-center gap-2 text-sm font-medium text-text-primary">
            <Icon name="gamepad" className="size-4 shrink-0 text-brand-text" />
            <span className="truncate">
              <span className="sr-only">{label}: </span>
              {name}
            </span>
          </span>
          <button type="button" className={buttonClass("ghost", "sm", "shrink-0")} onClick={() => onChange("")} disabled={disabled} aria-label={t("clear", { label })}>
            <Icon name="close" className="size-4" />
          </button>
        </div>
      </div>
    );
  }

  return (
    <div
      className={cn("relative", className)}
      onKeyDown={(event) => {
        if (event.key === "Escape" && trimmed) {
          event.stopPropagation();
          setQuery("");
        }
      }}
    >
      <SearchField
        label={label}
        showLabel={showLabel}
        size={size}
        value={query}
        disabled={disabled}
        maxLength={100}
        placeholder={t("placeholder")}
        aria-controls={trimmed ? `${id}-results` : undefined}
        aria-expanded={trimmed ? true : undefined}
        onChange={(event) => setQuery(event.target.value)}
      />
      {trimmed ? (
        <div id={`${id}-results`} role="group" aria-label={t("results")} className="absolute inset-x-0 top-full z-30 mt-1.5 overflow-hidden rounded-xl border border-border bg-surface shadow-popover">
          {!shown ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("searching")}</p>
          ) : shown.failed ? (
            <p role="alert" className="px-3 py-2.5 text-sm text-text-secondary">{t("failed")}</p>
          ) : shown.items.length === 0 ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("none")}</p>
          ) : (
            <ul className="max-h-72 overflow-y-auto">
              {shown.items.map((game) => (
                <li key={game.gameId} className="border-b border-border last:border-b-0">
                  <button
                    type="button"
                    className="flex min-h-11 w-full items-center gap-2 px-3 text-start text-sm font-medium text-text-primary hover:bg-surface-elevated focus-visible:bg-surface-elevated focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus"
                    onClick={() => {
                      onChange(game.gameId);
                      setQuery("");
                    }}
                  >
                    <Icon name="gamepad" className="size-4 shrink-0 text-text-secondary" />
                    <span className="truncate">{game.title}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      ) : null}
    </div>
  );
}
