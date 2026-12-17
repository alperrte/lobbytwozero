"use client";

import { useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { useLibrary } from "../hooks/use-library";
import { useLibraryMutation } from "../hooks/use-library-mutation";
import type { LibraryGameState } from "../types/library";

/**
 * Oyun sayfasındaki favori yıldızı. Oyuna sahip olmak/kütüphaneye eklemek gerekmez: Library favori işaretinde koleksiyon
 * kaydını sunucuda kendisi oluşturur (LIB-15). Yalnız oturum açık kullanıcıya gösterilir; durum sunucudan okunur ve tıklama
 * sonucu sunucu yanıtıyla doğrulanır (iyimser başarı yok). Hata sessiz geçilmez.
 */
export function LibraryFavoriteButton({ gameId, className }: { gameId: string; className?: string }) {
  const session = useSession();
  if (session.status !== "authenticated") return null;
  return <FavoriteStar key={session.me.accountId} gameId={gameId} className={className} />;
}

function FavoriteStar({ gameId, className }: { gameId: string; className?: string }) {
  const t = useTranslations("Library");
  const state = useLibrary<LibraryGameState>({ kind: "gameState", gameId });
  const mutation = useLibraryMutation();
  const favorite = state.data?.favorite ?? false;
  const ready = state.data !== undefined;

  async function toggle() {
    if (!ready) return;
    await mutation.run({ kind: "favorite", gameId, enabled: !favorite });
    // Belirsiz hata da durumu sunucudan yeniden okur; mutasyon otomatik tekrarlanmaz.
    state.reload();
  }

  return <span className={cn("inline-flex items-center gap-2", className)}>
    <button
      type="button"
      onClick={toggle}
      disabled={!ready || mutation.pending}
      aria-pressed={favorite}
      aria-label={t(favorite ? "unfavorite" : "markFavorite")}
      title={t(favorite ? "unfavorite" : "markFavorite")}
      className={cn(
        "inline-flex size-11 shrink-0 items-center justify-center rounded-xl border border-transparent bg-surface-elevated transition-colors duration-150 hover:border-control-border focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-60 motion-reduce:transition-none",
        favorite ? "text-warning" : "text-text-secondary hover:text-text-primary"
      )}
    >
      <Icon name="star" className="size-6" fill={favorite ? "currentColor" : "none"} />
    </button>
    <span role="status" className="sr-only">{mutation.saved ? t(favorite ? "favoriteAdded" : "favoriteRemoved") : ""}</span>
    {(mutation.error || state.error) ? <span role="alert" className="text-xs text-brand-text">{t("favoriteFailed")}</span> : null}
  </span>;
}
