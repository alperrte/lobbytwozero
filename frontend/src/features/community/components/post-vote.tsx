"use client";

import { useTranslations } from "next-intl";

import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { clearPostVote, votePost } from "../services/community-api";
import type { PostView, PostVote } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { ActionError } from "./community-ui";

/** Eski sunucu yanıtında `myVote` yoksa yalnız beğeni bilgisi vardır (beğeni = yukarı oy). */
function voteOf(post: PostView): PostVote | null {
  if (post.myVote !== undefined) return post.myVote;
  return post.likedByMe ? "UP" : null;
}

/** Oy düğmelerinin ortak görünümü (en az 44px dokunma hedefi). */
const pillBase =
  "inline-flex min-h-11 min-w-11 items-center justify-center gap-1.5 rounded-full border px-3 text-sm font-semibold tabular-nums transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-60";

/**
 * Yukarı/aşağı oy düğmeleri (COM-06 genişletmesi). Yeşil yukarı ve kırmızı aşağı ok her zaman renklidir; verilen oy dolu ok,
 * renkli kenar ve hafif zeminle belirtilir. Aynı oka yeniden basmak oyu kaldırır, karşı oka basmak yönü değiştirir. Sayaçlar
 * yalnız sunucu yanıtıyla değişir (iyimser güncelleme yok); misafir giriş sayfasına yönlendirilir.
 */
export function PostVoteControls({
  post,
  guest,
  onLogin,
  onChange
}: {
  post: PostView;
  guest: boolean;
  onLogin: () => void;
  onChange: (post: PostView) => void;
}) {
  const t = useTranslations("Community.post.vote");
  const myVote = voteOf(post);
  const ups = post.likeCount;
  const downs = post.downvoteCount ?? 0;

  // Aynı yöne tekrar basmak oyu kaldırır (DELETE), aksi halde oy verir/yönü değiştirir (PUT); sayaçlar sunucu yanıtından gelir.
  const cast = useAction(async (vote: PostVote) => {
    const state = await (myVote === vote ? clearPostVote(post.id) : votePost(post.id, vote));
    onChange({
      ...post,
      myVote: state.myVote,
      likedByMe: state.myVote === "UP",
      likeCount: state.likeCount,
      downvoteCount: state.downvoteCount
    });
  });

  function press(vote: PostVote) {
    if (guest) onLogin();
    else void cast.run(vote);
  }

  const upActive = myVote === "UP";
  const downActive = myVote === "DOWN";

  return (
    <>
      <div role="group" aria-label={t("group")} className="inline-flex items-center gap-1.5">
        <button
          type="button"
          className={cn(
            pillBase,
            upActive
              ? "border-success/60 bg-success/15 text-text-primary"
              : "border-border bg-surface text-text-secondary hover:border-success/50 hover:bg-success/10 hover:text-text-primary"
          )}
          aria-pressed={upActive}
          aria-label={upActive ? t("upRemove", { count: ups }) : t("up", { count: ups })}
          disabled={cast.pending}
          onClick={() => press("UP")}
        >
          <CommunityIcon name="voteUp" filled={upActive} className="size-[18px] text-success" />
          <span aria-hidden="true">{ups}</span>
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
          aria-label={downActive ? t("downRemove", { count: downs }) : t("down", { count: downs })}
          disabled={cast.pending}
          onClick={() => press("DOWN")}
        >
          <CommunityIcon name="voteDown" filled={downActive} className="size-[18px] text-primary" />
          <span aria-hidden="true">{downs}</span>
        </button>
      </div>
      {cast.error ? (
        <div className="basis-full">
          <ActionError error={cast.error} />
        </div>
      ) : null}
    </>
  );
}
