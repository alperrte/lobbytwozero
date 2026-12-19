"use client";
import { useState } from "react";
import { useTranslations } from "next-intl";
import { useHardwareMutation } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { cn } from "@/shared/utils/cn";
import { ovalButtonFrame } from "@/shared/components/ui/button-styles";
import type { DealPost, DealVote, DealVoteDirection } from "../types/hardware";

/**
 * Oy durumu sunucu yanıtından güncellenir; liste yeniden yüklenmez. Gönderi nesnesi tazelenince (yeniden yükleme)
 * yerel durum bırakılır ve sunucudaki sayılar geçerli olur.
 */
export function useDealVote(post: DealPost) {
  const [local, setLocal] = useState<{ post: DealPost; vote: DealVote }>();
  const mutation = useHardwareMutation();
  const vote: Omit<DealVote, "voted"> = local?.post === post ? local.vote
    : { upvoteCount: post.upvoteCount, downvoteCount: post.downvoteCount, viewerVote: post.viewerVote };
  /** Seçili yöne tekrar basmak oyu geri alır; karşı yöne basmak aynı oyu taşır. */
  async function cast(direction: DealVoteDirection) {
    const result = await mutation.run(() => vote.viewerVote === direction ? hardwareApi.unvoteDealPost(post.id) : hardwareApi.voteDealPost(post.id, direction));
    if (result) setLocal({ post, vote: result });
  }
  return { ...vote, cast, pending: mutation.pending, error: mutation.error };
}

type Props = { vote: ReturnType<typeof useDealVote>; own: boolean; disabled?: boolean; className?: string };

/** Ortak düğme sisteminin 40px boyutu; yön rengi yalnız semantik tokenlardan (`success`, `primary`) gelir. */
const base = cn(ovalButtonFrame("compact"), "tabular-nums");
const idle = "bg-surface text-text-primary enabled:hover:bg-surface-elevated";

function Arrow({ down = false, filled, className }: { down?: boolean; filled: boolean; className?: string }) {
  return <svg viewBox="0 0 24 24" aria-hidden="true" fill={filled ? "currentColor" : "none"} stroke="currentColor" strokeWidth="2" strokeLinejoin="round"
    className={`size-4 ${down ? "rotate-180" : ""} ${className ?? ""}`}><path d="M12 3.5 20.5 13H16v7.5H8V13H3.5z" /></svg>;
}

/** Gönderi oyları: yeşil yukarı, kırmızı aşağı. Seçili değilken içi boş, seçilince dolu ikon ve `aria-pressed`. */
export function DealVoteControl({ vote, own, disabled = false, className = "" }: Props) {
  const t = useTranslations("Hardware.deals");
  const up = vote.viewerVote === "UP";
  const down = vote.viewerVote === "DOWN";
  const blocked = own || disabled || vote.pending;
  const title = own ? t("voteOwn") : undefined;
  return <div role="group" aria-label={t("vote.label")} className={`inline-flex gap-1.5 ${own ? "opacity-75" : ""} ${className}`}>
    <button type="button" aria-pressed={up} aria-label={t("vote.up", { count: vote.upvoteCount })} title={title} disabled={blocked} onClick={() => vote.cast("UP")}
      className={cn(base, "border-success", up ? "bg-success text-background hover:bg-success" : idle)}>
      <Arrow filled={up} className={up ? "" : "text-success"} />{vote.upvoteCount}
    </button>
    <button type="button" aria-pressed={down} aria-label={t("vote.down", { count: vote.downvoteCount })} title={title} disabled={blocked} onClick={() => vote.cast("DOWN")}
      className={cn(base, "border-primary", down ? "bg-primary text-primary-foreground hover:bg-primary" : idle)}>
      <Arrow down filled={down} className={down ? "" : "text-primary"} />{vote.downvoteCount}
    </button>
  </div>;
}
