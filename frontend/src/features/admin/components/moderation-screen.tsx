"use client";

import { useTranslations } from "next-intl";
import { useEffect, useState, type FormEvent } from "react";
import { useRequireSession } from "@/features/auth";
import { fetchPost } from "@/features/community/services/community-api";
import { communitySend } from "@/features/community/services/community-http";
import type { PostView } from "@/features/community/types/community.types";
import { apiRequest } from "@/shared/lib/api/client";
import { Link } from "@/shared/lib/i18n/navigation";

type Case = {
  id: string;
  postId: string;
  authorId: string;
  reportCount: number;
  status: "OPEN" | "RESOLVED";
  pendingAction: "HIDE" | "RESTORE" | null;
  failedAction: "HIDE" | "RESTORE" | null;
};

const casesPath = "/api/v1/admin/moderation/cases";
const button = "min-h-11 rounded-control border border-control-border px-3 text-sm font-semibold disabled:opacity-50";

function CaseActions({ item, accountId, onSubmitted }: { item: Case; accountId: string; onSubmitted: () => void }) {
  const t = useTranslations("AdminModeration");
  const community = useTranslations("Community.post.contentType");
  const [post, setPost] = useState<PostView | null>(null);
  const [preview, setPreview] = useState<"closed" | "loading" | "unavailable" | "open">("closed");
  const [pending, setPending] = useState(false);
  const [feedback, setFeedback] = useState<"accepted" | "failed" | null>(null);
  const action = item.status === "OPEN" ? "HIDE" : "RESTORE";
  const ownContent = item.authorId === accountId;

  async function reveal() {
    setPreview("loading");
    try {
      setPost(await fetchPost(item.postId));
      setPreview("open");
    } catch {
      setPreview("unavailable");
    }
  }

  async function decide(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending || item.pendingAction || feedback === "accepted") return;
    const reason = String(new FormData(event.currentTarget).get("reason") ?? "").trim();
    if (!reason) return;
    setPending(true);
    setFeedback(null);
    try {
      await communitySend(`${casesPath}/${item.id}/actions`, "POST", { action, reason });
      setPreview("closed");
      setPost(null);
      setFeedback("accepted");
      onSubmitted();
    } catch {
      setFeedback("failed");
    } finally {
      setPending(false);
    }
  }

  return <li className="space-y-3 rounded-control border border-border p-4">
    <p>{t("reports", { count: item.reportCount })} · {t(item.status)}</p>
    <p className="break-all text-sm text-text-secondary">{t("author", { id: item.authorId })}</p>
    <Link className="break-all text-brand-text underline" href={{ pathname: "/community/posts/[postId]", params: { postId: item.postId } }}>
      {t("post", { id: item.postId })}
    </Link>
    {!item.pendingAction && item.status === "OPEN" && <div>
      <button className={button} disabled={preview === "loading"} onClick={preview === "open" ? () => setPreview("closed") : reveal}>
        {t(preview === "open" ? "closePreview" : "reveal")}
      </button>
      {preview === "unavailable" && <p role="status">{t("previewUnavailable")}</p>}
      {preview === "open" && post && <div className="max-w-prose space-y-2">
        {post.contentType && <p>{community(post.contentType)}</p>}
        {post.gameId && <Link href={{ pathname: "/games/[gameId]", params: { gameId: post.gameId } }}>{t("game")}</Link>}
        {post.title && <h2 className="font-semibold">{post.title}</h2>}
        <p className="whitespace-pre-wrap break-words">{post.body}</p>
      </div>}
    </div>}
    {item.failedAction && !item.pendingAction && <p role="alert">{t("deliveryFailed")}</p>}
    {item.pendingAction ? <p role="status">{t("queued")}</p> : ownContent ? <p role="status">{t("ownContent")}</p> :
      <form onSubmit={decide} className="flex flex-wrap items-end gap-3">
        <label className="grid gap-1 text-sm">{t("reason")}
          <input name="reason" required maxLength={500} className="min-h-11 rounded-control border border-control-border bg-background px-2" />
        </label>
        <button className={button} disabled={pending || feedback === "accepted"}>{t(action)}</button>
      </form>}
    {feedback && <p role="status">{t(feedback)}</p>}
  </li>;
}

function Queue({ accountId }: { accountId: string }) {
  const t = useTranslations("AdminModeration");
  const [items, setItems] = useState<Case[]>();
  const [failed, setFailed] = useState(false);
  const [request, setRequest] = useState({ page: 0, revision: 0 });
  const refresh = () => setRequest(value => ({ ...value, revision: value.revision + 1 }));
  useEffect(() => {
    const controller = new AbortController();
    apiRequest<Case[]>(`${casesPath}?page=${request.page}`, { signal: controller.signal, cache: "no-store" })
      .then(result => { if (!controller.signal.aborted) { setItems(result); setFailed(false); } })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    return () => controller.abort();
  }, [request]);

  return <div className="space-y-4">
    <button onClick={refresh} className={button}>{t("refresh")}</button>
    {failed ? <p role="alert">{t("loadFailed")}</p> : !items ? <p role="status">{t("loading")}</p> :
      items.length === 0 ? <p>{t("empty")}</p> :
        <ul className="space-y-3">{items.map(item => <CaseActions key={`${item.id}:${item.status}`} item={item} accountId={accountId} onSubmitted={refresh} />)}</ul>}
    <nav aria-label={t("pagination")} className="flex gap-2">
      <button className={button} disabled={request.page === 0}
        onClick={() => setRequest(value => ({ ...value, page: value.page - 1 }))}>{t("previous")}</button>
      <button className={button} disabled={items?.length !== 20 || request.page >= 10000}
        onClick={() => setRequest(value => ({ ...value, page: value.page + 1 }))}>{t("next")}</button>
    </nav>
  </div>;
}

export function ModerationScreen() {
  const t = useTranslations("AdminModeration");
  const session = useRequireSession();
  return <section className="space-y-5">
    <h1 className="font-display text-3xl font-semibold">{t("title")}</h1>
    {session.status === "authenticated" &&
      (session.me.roles.some(role => role === "ADMIN" || role === "MODERATOR") ? <Queue accountId={session.me.accountId} /> : <p>{t("forbidden")}</p>)}
  </section>;
}
