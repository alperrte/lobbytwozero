"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { cn } from "@/shared/utils/cn";
import { useDebouncedSearch } from "../hooks/use-debounced-search";
import { useGames } from "../hooks/use-directory";
import { LIMITS } from "../schemas/content.schema";
import { searchGames } from "../services/content-api";

/**
 * Oyun seçici: Game yerel katalog araması (`/games/search`, anonim; gecikmeli ve iptal edilebilir, bkz. `useDebouncedSearch`). Seçim yalnız kimliği taşır; içerik
 * bağlanırken geçerliliği content-service game-service'te doğrular (yoksa 422). Sonuç listesi alanın altında açılır ve
 * Escape ile kapanır; seçili oyun adıyla gösterilir ve tek düğmeyle kaldırılır.
 */
export function GamePicker({
  label,
  value,
  onChange,
  disabled = false,
  size = "md",
  showLabel = true,
  className
}: {
  label: string;
  value: string;
  onChange: (gameId: string) => void;
  disabled?: boolean;
  size?: "sm" | "md";
  showLabel?: boolean;
  className?: string;
}) {
  const t = useTranslations("Content.game");
  const id = useId();
  const lookup = useGames([value || null]);
  // Seçili oyunun adı toplu uçtan okunur (kimlik başına ayrı istek yok).
  const selected = value ? lookup(value) : null;
  const [query, setQuery] = useState("");
  const trimmed = query.trim();
  // Yalnız metin varken aranır (oyun listesi toptan çekilmez); `undefined` hâlâ aranıyor demektir.
  const shown = useDebouncedSearch(trimmed, trimmed !== "", searchGames);

  // Seçili durum: oyun adı (yüklenirken ya da okunamazken nötr metin), kaldırma düğmesiyle.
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

  // Seçim yok: arama kutusu; sonuç listesi metin yazıldıkça açılır ve Escape ile kapanır.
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
        maxLength={LIMITS.searchMax}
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
