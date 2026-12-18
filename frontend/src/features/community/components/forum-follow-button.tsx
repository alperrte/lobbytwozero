"use client";

import { useTranslations } from "next-intl";
import { cn } from "@/shared/utils/cn";
import { useFollowAction, useFollowLookup } from "../hooks/use-forum-follow";
import { useLoginRedirect } from "../hooks/use-login-redirect";
import type { Viewer } from "../hooks/use-viewer";
import type { Forum, ForumFollowState } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { describeError } from "./community-ui";

/**
 * Forum takip düğmesi. Takip edilmiyorsa birincil "Takip et", takip ediliyorsa sakin "Takip ediliyor" (basılı durum:
 * `aria-pressed`); tıklamak takibi bırakır. Misafir girişe yönlenir. Durum ve sayaç yalnız sunucu yanıtıyla değişir;
 * hata düğmenin altında kısa bir mesajla gösterilir.
 */
export function ForumFollowButton({
  forum,
  viewer,
  size = "md",
  onChanged
}: {
  forum: Pick<Forum, "id" | "title" | "followedByMe" | "followerCount">;
  viewer: Viewer;
  size?: "sm" | "md";
  onChanged?: (state: ForumFollowState) => void;
}) {
  const t = useTranslations("Community");
  const lookup = useFollowLookup();
  const goLogin = useLoginRedirect();
  const action = useFollowAction(onChanged);
  const { following } = lookup(forum);
  // Dar panel satırında kısa etiket, forum adının kesilmesini azaltır.
  const label = following ? t(size === "sm" ? "follow.followingShort" : "follow.following") : t("follow.follow");

  return (
    <span className="inline-flex shrink-0 flex-col items-end">
      <button
        type="button"
        aria-pressed={viewer.status === "authenticated" ? following : undefined}
        aria-label={following ? t("follow.unfollowAria", { forum: forum.title }) : t("follow.followAria", { forum: forum.title })}
        disabled={action.pending || viewer.status === "loading"}
        onClick={() => (viewer.status === "authenticated" ? void action.run(forum.id, !following) : goLogin())}
        className={cn(
          "inline-flex items-center justify-center gap-1.5 rounded-control border font-semibold transition-colors disabled:cursor-wait disabled:opacity-60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
          size === "sm" ? "min-h-9 px-2.5 text-xs" : "min-h-10 px-3.5 text-sm",
          following
            ? "border-control-border bg-surface-elevated text-text-primary hover:border-text-secondary"
            : "border-primary bg-primary text-primary-foreground hover:border-secondary hover:bg-secondary"
        )}
      >
        <CommunityIcon name={following ? "check" : "plus"} className={size === "sm" ? "size-3.5" : "size-4"} />
        <span>{label}</span>
      </button>
      {action.error ? (
        <FollowError error={action.error} />
      ) : null}
    </span>
  );
}

function FollowError({ error }: { error: unknown }) {
  const t = useTranslations("Community");
  return (
    <span role="alert" className="mt-1 max-w-[12rem] text-right text-xs text-brand-text">
      {describeError(t, error)}
    </span>
  );
}
