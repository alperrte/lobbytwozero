"use client";

import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { cn } from "@/shared/utils/cn";
import { primeGames, useGames } from "../hooks/use-directory";
import { searchGames } from "../services/community-api";
import { isAbort } from "../services/community-errors";
import { SEARCH_DEBOUNCE_MS } from "../services/post-query";
import type { GameCard } from "../types/community.types";
import { actionClass, buttonClass } from "./community-ui";

/** Bir arama sorgusunun sonucu (`q` hangi sorguya ait olduğunu gösterir; eski sorgunun sonucu gösterilmez). */
type SearchResult = { q: string; items: GameCard[]; failed: boolean };

/**
 * Oyun seçici: Game Service yerel katalog araması (`/games/search`, anonim). Seçim yalnız kimliği taşır; geçerliliği
 * Community sunucusu game-service'te doğrular (yoksa/yayında değilse 422). Katalog boşsa dürüst boş durum gösterilir.
 * Seçilen oyunun adı ve kapağı arama sonucundan önbelleğe yazılır; düzenlemede ya da yenilemede kimlik Game Service'in
 * toplu kart ucundan (`/games/batch`) çözülür. Ad henüz gelmediyse yedek etiket gösterilir.
 */
export function GamePicker({
  id,
  label,
  value,
  onChange,
  disabled = false,
  describedBy
}: {
  id: string;
  label: string;
  value: string;
  onChange: (gameId: string) => void;
  disabled?: boolean;
  describedBy?: string;
}) {
  const t = useTranslations("Community.game");
  const lookup = useGames([value || null]);
  const selected = value ? lookup(value) : null;
  const [query, setQuery] = useState("");
  const [result, setResult] = useState<SearchResult>();
  const trimmed = query.trim();

  useEffect(() => {
    if (!trimmed) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      searchGames(trimmed, controller.signal).then(
        (items) => setResult({ q: trimmed, items, failed: false }),
        (error: unknown) => {
          if (!isAbort(error)) setResult({ q: trimmed, items: [], failed: true });
        }
      );
    }, SEARCH_DEBOUNCE_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [trimmed]);

  const shown = result && result.q === trimmed ? result : undefined;

  if (value) {
    return (
      <div>
        <span id={`${id}-label`} className="mb-1.5 block text-sm font-medium text-text-primary">
          {label}
        </span>
        <div className="flex min-h-11 items-center justify-between gap-3 rounded-control border border-control-border bg-background px-3 py-1.5">
          <span className="flex min-w-0 items-center gap-3">
            <GameCover url={selected?.coverUrl ?? null} />
            <span className="truncate text-sm font-medium text-text-primary">{selected?.title ?? t("selected")}</span>
          </span>
          <button type="button" className={cn(actionClass, "shrink-0")} onClick={() => onChange("")} disabled={disabled}>
            {t("clear")}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div>
      <SearchField
        id={id}
        label={label}
        showLabel
        value={query}
        disabled={disabled}
        aria-describedby={describedBy}
        placeholder={t("placeholder")}
        onChange={(event) => setQuery(event.target.value)}
      />
      {trimmed ? (
        <div className="mt-2 rounded-control border border-border bg-surface" role="group" aria-label={t("results")}>
          {!shown ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">
              {t("searching")}
            </p>
          ) : shown.failed ? (
            <p role="alert" className="px-3 py-2.5 text-sm text-text-secondary">
              {t("failed")}
            </p>
          ) : shown.items.length === 0 ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">
              {t("none")}
            </p>
          ) : (
            <ul>
              {shown.items.map((game) => (
                <li key={game.gameId} className="border-b border-border last:border-b-0">
                  <button
                    type="button"
                    className={cn(buttonClass, "w-full justify-start gap-3 rounded-none border-0 bg-transparent font-medium")}
                    onClick={() => {
                      primeGames([game]);
                      onChange(game.gameId);
                      setQuery("");
                    }}
                  >
                    <GameCover url={game.coverUrl} />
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

/** Oyun kapağı küçük resmi (Game Service `coverUrl`, yalnız https). Kapak yoksa aynı boyutta nötr yer tutucu. */
export function GameCover({ url, className }: { url: string | null; className?: string }) {
  return (
    <span aria-hidden className={cn("h-8 w-14 shrink-0 overflow-hidden rounded-sm border border-border bg-surface-elevated", className)}>
      {url ? (
        // Dış katalog görseli; boyutu küçük ve sabit, Next görsel vekili bu kaynak için tanımlı değil.
        // eslint-disable-next-line @next/next/no-img-element
        <img src={url} alt="" loading="lazy" decoding="async" referrerPolicy="no-referrer" className="size-full object-cover" />
      ) : null}
    </span>
  );
}
