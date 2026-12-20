"use client";

import { useTranslations } from "next-intl";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { useRequireSession } from "@/features/auth";
import { commentHref } from "@/features/community/services/comment-chain";
import { communityAdminApi, type AdminTarget } from "@/features/community/services/community-admin-api";
import { fetchPost } from "@/features/community/services/community-api";
import { communitySend } from "@/features/community/services/community-http";
import { fetchContentModerationTarget, type ContentModerationTarget } from "@/features/content";
import type { PostView } from "@/features/community/types/community.types";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { PageNavigation } from "@/shared/components/ui/page-navigation";
import { apiRequest } from "@/shared/lib/api/client";
import { Link } from "@/shared/lib/i18n/navigation";
import { isHardwareCase, type Case, type Decision, type FailureReason } from "../types/moderation.types";
import { HardwareCaseDetail } from "./hardware-case-detail";

/** Gizleme ve rapor reddi açık vakada, geri açma gizlenmiş vakada verilir (sunucu aynı kuralı 409 ile uygular). */
function decisionsFor(status: Case["status"]): Decision[] {
  if (status === "OPEN") return ["HIDE", "DISMISS"];
  return status === "RESOLVED" ? ["RESTORE"] : [];
}

const casesPath = "/api/v1/admin/moderation/cases";
/** Donanım kararı teslim edilene kadar liste bu aralıkla, sınırlı sayıda yenilenir; sonrası "Listeyi yenile" düğmesidir. */
const APPLY_POLL_MS = 3000;
const APPLY_POLL_LIMIT = 20;
const button = "min-h-11 rounded-control border border-control-border px-3 text-sm font-semibold disabled:opacity-50";

function CaseActions({ item, accountId, onSubmitted }: { item: Case; accountId: string; onSubmitted: () => void }) {
  const t = useTranslations("AdminModeration");
  const hardwareText = useTranslations("AdminModeration.hardware");
  const community = useTranslations("Community.post.contentType");
  const [post, setPost] = useState<PostView | null>(null);
  const [comment, setComment] = useState<AdminTarget | null>(null);
  const [news, setNews] = useState<ContentModerationTarget | null>(null);
  const [preview, setPreview] = useState<"closed" | "loading" | "unavailable" | "open">("closed");
  const [pending, setPending] = useState(false);
  const [feedback, setFeedback] = useState<"accepted" | "failed" | null>(null);
  const [confirmReason, setConfirmReason] = useState<string | null>(null);
  const sending = useRef(false);
  const hardware = isHardwareCase(item);
  const isNewsCase = item.targetType === "NEWS" || item.targetType === "NEWS_COMMENT";
  const isComment = item.targetType === "COMMENT" || item.targetType === "NEWS_COMMENT";
  const postId = item.postId ?? item.targetId;
  const decisions = decisionsFor(item.status);
  const chosen = useRef<Decision | null>(null);
  const ownContent = item.authorId === accountId;
  const label = (decision: Decision) => {
    if (hardware) return hardwareText(`actions.${decision}`);
    if (decision === "DISMISS") return t(decision);
    if (item.targetType === "NEWS") return t(`${decision}_NEWS`);
    return t(isComment ? `${decision}_COMMENT` : decision);
  };

  async function reveal() {
    setPreview("loading");
    try {
      if (item.targetType === "NEWS" || item.targetType === "NEWS_COMMENT") setNews(await fetchContentModerationTarget(item.targetType, item.targetId));
      else if (isComment) setComment(await communityAdminApi.target("COMMENT", item.targetId));
      else setPost(await fetchPost(postId));
      setPreview("open");
    } catch {
      setPreview("unavailable");
    }
  }

  function decide(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const action = chosen.current ?? decisions[0];
    if (pending || item.pendingAction || feedback === "accepted" || !action) return;
    const reason = String(new FormData(event.currentTarget).get("reason") ?? "").trim();
    if (!reason) return;
    // Donanım içeriğini kaldırmak sahibine bildirim gönderir; karar açık onayla iletilir.
    if (hardware && action === "HIDE") setConfirmReason(reason);
    else void send(action, reason);
  }

  async function send(action: Decision, reason: string) {
    if (sending.current) return;
    sending.current = true;
    setPending(true);
    setFeedback(null);
    try {
      await communitySend(`${casesPath}/${item.id}/actions`, "POST", { action, reason });
      setPreview("closed");
      setPost(null);
      setComment(null);
      setNews(null);
      setFeedback("accepted");
      onSubmitted();
    } catch {
      setFeedback("failed");
    } finally {
      sending.current = false;
      setPending(false);
      setConfirmReason(null);
    }
  }

  return <li data-case-target-id={item.targetId} data-case-target-type={item.targetType} data-case-status={item.status}
    className="space-y-3 rounded-control border border-border p-4">
    {hardware && <h2 className="font-semibold">{hardwareText(`type.${item.targetType}`)}</h2>}
    <p>{t("reports", { count: item.reportCount })} · {hardware ? hardwareText(`status.${item.status}`) : t(item.status)}</p>
    <p className="break-all text-sm text-text-secondary">{t("author", { id: item.authorId })}</p>
    {hardware ? <HardwareCaseDetail item={item} /> :
      item.targetType === "NEWS" ? <Link className="break-all text-brand-text underline" href={{ pathname: "/community/news/[contentId]", params: { contentId: item.targetId } }}>
        {t("news", { id: item.targetId })}
      </Link> :
      item.targetType === "NEWS_COMMENT" ? <p className="break-all text-sm">{t("newsComment", { id: item.targetId })}</p> :
      isComment ? <p className="break-all text-sm">{t("comment", { id: item.targetId })}</p> :
      <Link className="break-all text-brand-text underline" href={{ pathname: "/community/posts/[postId]", params: { postId } }}>
        {t("post", { id: postId })}
      </Link>}
    {!hardware && !item.pendingAction && item.status === "OPEN" && <div>
      <button className={button} disabled={preview === "loading"} onClick={preview === "open" ? () => setPreview("closed") : reveal}>
        {t(preview === "open" ? "closePreview" : isComment ? "revealComment" : isNewsCase ? "revealNews" : "reveal")}
      </button>
      {preview === "unavailable" && <p role="status">{t(isComment ? "commentPreviewUnavailable" : isNewsCase ? "newsPreviewUnavailable" : "previewUnavailable")}</p>}
      {preview === "open" && news && <div className="max-w-prose space-y-2">
        {news.contentType === "ANNOUNCEMENT" && <p className="text-sm font-semibold">{t("officialNews")}</p>}
        {news.title && <h2 className="font-semibold">{news.title}</h2>}
        {news.body && <p className="line-clamp-[12] whitespace-pre-wrap break-words">{news.body}</p>}
        <Link className="text-brand-text underline" href={news.targetType === "NEWS_COMMENT"
          ? { pathname: "/community/news/[contentId]", params: { contentId: news.contentId }, query: { comment: news.targetId }, hash: `comment-${news.targetId}` }
          : { pathname: "/community/news/[contentId]", params: { contentId: news.contentId } }}>
          {t(news.targetType === "NEWS_COMMENT" ? "openNewsComment" : "openNews")}
        </Link>
      </div>}
      {preview === "open" && comment && <div className="max-w-prose space-y-2">
        <p className="whitespace-pre-wrap break-words">{comment.body}</p>
        <Link className="text-brand-text underline" href={commentHref(comment.postId, comment.targetId)}>{t("openComment")}</Link>
      </div>}
      {preview === "open" && post && <div className="max-w-prose space-y-2">
        {post.contentType && <p>{community(post.contentType)}</p>}
        {post.gameId && <Link href={{ pathname: "/games/[gameId]", params: { gameId: post.gameId } }}>{t("game")}</Link>}
        {post.title && <h2 className="font-semibold">{post.title}</h2>}
        <p className="whitespace-pre-wrap break-words">{post.body}</p>
      </div>}
    </div>}
    {item.failedAction && !item.pendingAction && <p role="alert">
      {hardware ? hardwareText(hardwareFailureKey(item.failureReason)) : t(isNewsCase ? "deliveryFailedNews" : "deliveryFailed")}</p>}
    {item.pendingAction ? <p role="status">{hardware ? hardwareText("queued") : t(isNewsCase ? "queuedNews" : "queued")}</p> :
      ownContent ? <p role="status">{hardware ? hardwareText("ownContent") : t(isComment ? "ownComment" : "ownContent")}</p> :
      decisions.length > 0 && <form onSubmit={decide} className="flex flex-wrap items-end gap-3">
        <label className="grid gap-1 text-sm">{t("reason")}
          <input name="reason" required maxLength={500} className="min-h-11 rounded-control border border-control-border bg-background px-2" />
        </label>
        {decisions.map(decision => <button key={decision} className={button} disabled={pending || feedback === "accepted"}
          onClick={() => { chosen.current = decision; }}>{label(decision)}</button>)}
      </form>}
    {feedback && <p role="status">{t(feedback)}</p>}
    {confirmReason !== null && <ConfirmDialog
      tone="danger"
      title={hardwareText(`confirm.title.${item.targetType}`)}
      description={hardwareText("confirm.description")}
      confirmLabel={hardwareText("confirm.accept")}
      cancelLabel={hardwareText("confirm.cancel")}
      busy={pending}
      onConfirm={() => void send("HIDE", confirmReason)}
      onCancel={() => setConfirmReason(null)}
    />}
  </li>;
}

/**
 * Donanım kararının başarısızlık nedenini admin'e anlaşılır iletiye çevirir. Kalıcı iş kuralı reddi (ör. pasif
 * ürün) yeniden denenmez ve kendi açıklamasıyla gösterilir; geçici hatalarla deneme hakkının bitmesi ve bilinmeyen
 * değerler genel teslim hatası iletisine düşer.
 */
function hardwareFailureKey(reason: FailureReason | null | undefined) {
  if (reason === "HARDWARE_PRODUCT_INACTIVE") return "productInactive";
  if (reason === "TARGET_REJECTED") return "targetRejected";
  return "deliveryFailed";
}

/**
 * Durum değişince kartın yerel durumu sıfırlanır. Donanım kartı otomatik yenilendiğinden teslim hatasında da sıfırlanır;
 * yoksa "Karar kaydedildi" durumu yeniden karar vermeyi engeller.
 */
const caseKey = (item: Case) => isHardwareCase(item) ? `${item.id}:${item.status}:${item.failedAction}` : `${item.id}:${item.status}`;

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

  const applying = items?.some(item => isHardwareCase(item) && item.pendingAction) ?? false;
  const polls = useRef(0);
  useEffect(() => {
    if (!applying) {
      polls.current = 0;
      return;
    }
    if (polls.current >= APPLY_POLL_LIMIT) return;
    const timer = setTimeout(() => {
      polls.current += 1;
      setRequest(value => ({ ...value, revision: value.revision + 1 }));
    }, APPLY_POLL_MS);
    return () => clearTimeout(timer);
  }, [applying, items]);

  return <div className="space-y-4">
    <button onClick={refresh} className={button}>{t("refresh")}</button>
    {failed ? <p role="alert">{t("loadFailed")}</p> : !items ? <p role="status">{t("loading")}</p> :
      items.length === 0 ? <p>{t("empty")}</p> :
        <ul className="space-y-3">{items.map(item => <CaseActions key={caseKey(item)} item={item} accountId={accountId} onSubmitted={refresh} />)}</ul>}
    <PageNavigation label={t("pagination")} previous={t("previous")} next={t("next")} className="flex gap-2"
      buttonClassName={button} hasPrevious={request.page > 0} hasNext={items?.length === 20 && request.page < 10000}
      onPrevious={() => setRequest(value => ({ ...value, page: value.page - 1 }))}
      onNext={() => setRequest(value => ({ ...value, page: value.page + 1 }))} />
  </div>;
}

/** Kuyruk ve karar formu; yönetim konsolunun "Raporlar" bölümü de bunu gösterir (rol denetimi sunucudadır). */
export function ModerationQueue() {
  const t = useTranslations("AdminModeration");
  const session = useRequireSession();
  if (session.status !== "authenticated") return null;
  return session.me.roles.some(role => role === "ADMIN" || role === "MODERATOR")
    ? <Queue accountId={session.me.accountId} /> : <p>{t("forbidden")}</p>;
}

export function ModerationScreen() {
  const t = useTranslations("AdminModeration");
  return <section className="space-y-5">
    <h1 className="font-display text-3xl font-semibold">{t("title")}</h1>
    <ModerationQueue />
  </section>;
}
