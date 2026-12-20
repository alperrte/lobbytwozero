"use client";

import { useTranslations } from "next-intl";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { clearContentVote, voteContent } from "../services/content-api";
import type { Interaction, VoteDirection } from "../types/content.types";
import { ActionError } from "./content-ui";

/** Oy oku (dolu = verilmiş oy). Content'e özeldir; Topluluk oy bileşeni kullanılmaz ve değiştirilmez. */
function VoteArrow({ direction, filled, className }: { direction: VoteDirection; filled: boolean; className?: string }) {
  const d = direction === "UP" ? "M12 4 4.500 12.500H9V20h6v-7.500h4.500L12 4Z" : "M12 20 4.500 11.500H9V4h6v7.500h4.500L12 20Z";
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" fill={filled ? "currentColor" : "none"} stroke="currentColor" strokeWidth={1.8} strokeLinejoin="round" className={className}>
      <path d={d} />
    </svg>
  );
}

/** Yuvarlak çerçeveli oy hapı: 44 px dokunma alanı, ok + sayı. */
const pillBase =
  "inline-flex min-h-11 min-w-11 items-center justify-center gap-1.5 rounded-full border px-3 text-sm font-semibold tabular-nums transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-60";

/**
 * Haber oyu: yukarı ve aşağı oy AYRI gösterilir (toplam skor yoktur). Yeşil yukarı ok ve kırmızı aşağı ok her zaman renklidir
 * ve kendi yuvarlak çerçevesindedir; sayı okun hemen yanındadır. Verilen oy dolu ok, renkli kenar ve hafif zeminle belirtilir
 * (`aria-pressed`). Aynı oka yeniden basmak oyu kaldırır, karşı oka basmak yönü değiştirir; kişi başı tek oy sunucuda saklanır.
 * Sayılar yalnız sunucu yanıtından gelir (`upvoteCount`, `downvoteCount`; iyimser güncelleme ya da skordan tahmin yok); misafir
 * giriş sayfasına yönlendirilir. Yayımlanmamış içerikte (profil listesindeki taslak/kaldırılmış) oy verilemez.
 */
export function NewsVote({
  contentId,
  interaction,
  guest,
  disabled = false,
  onLogin,
  onChange
}: {
  contentId: string;
  interaction: Interaction;
  guest: boolean;
  disabled?: boolean;
  onLogin: () => void;
  onChange: (interaction: Interaction) => void;
}) {
  const t = useTranslations("Content.vote");
  const { myVote, upvoteCount, downvoteCount } = interaction;
  // Aynı yöne yeniden basmak oyu geri alır, farklı yöne basmak yönü değiştirir; sayılar yalnız sunucu yanıtından alınır.
  const cast = useAction(async (vote: VoteDirection) => {
    const state = await (myVote === vote ? clearContentVote(contentId) : voteContent(contentId, vote));
    onChange({ ...interaction, myVote: state.myVote, upvoteCount: state.upvoteCount, downvoteCount: state.downvoteCount, score: state.score });
  });

  // Misafir giriş sayfasına yönlendirilir; oturumlu kullanıcıda eylem tek uçuşludur.
  function press(vote: VoteDirection) {
    if (guest) onLogin();
    else void cast.run(vote);
  }

  const upActive = myVote === "UP";
  const downActive = myVote === "DOWN";
  // İstek sürerken ve oy verilemeyen içerikte (yayımlanmamış) iki düğme de kilitlenir.
  const busy = cast.pending || disabled;

  return (
    <>
      <div role="group" aria-label={t("groupSplit", { up: upvoteCount, down: downvoteCount })} className="inline-flex items-center gap-1.5">
        <button
          type="button"
          className={cn(
            pillBase,
            upActive
              ? "border-success/60 bg-success/15 text-text-primary"
              : "border-border bg-surface text-text-secondary hover:border-success/50 hover:bg-success/10 hover:text-text-primary"
          )}
          aria-pressed={upActive}
          aria-label={upActive ? t("upRemove", { count: upvoteCount }) : t("up", { count: upvoteCount })}
          disabled={busy}
          onClick={() => press("UP")}
        >
          <VoteArrow direction="UP" filled={upActive} className="size-[18px] text-success" />
          <span aria-hidden="true">{upvoteCount}</span>
        </button>
        <button
          type="button"
          className={cn(
            pillBase,
            downActive
              ? "border-primary/60 bg-primary/12 text-text-primary"
              : "border-border bg-surface text-text-secondary hover:border-primary/50 hover:bg-primary/10 hover:text-text-primary"
          )}
          aria-pressed={downActive}
          aria-label={downActive ? t("downRemove", { count: downvoteCount }) : t("down", { count: downvoteCount })}
          disabled={busy}
          onClick={() => press("DOWN")}
        >
          <VoteArrow direction="DOWN" filled={downActive} className="size-[18px] text-primary" />
          <span aria-hidden="true">{downvoteCount}</span>
        </button>
      </div>
      {/* Güncel sayılar ekran okuyucuya canlı bölgeyle duyurulur (sayılar yalnız sunucu yanıtıyla değişir). */}
      <span aria-live="polite" className="sr-only">
        {t("liveSplit", { up: upvoteCount, down: downvoteCount })}
      </span>
      {cast.error ? (
        <div className="basis-full">
          <ActionError error={cast.error} operation="vote" />
        </div>
      ) : null}
    </>
  );
}
