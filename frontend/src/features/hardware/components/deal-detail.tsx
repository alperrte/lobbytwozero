"use client";
import { useState, type FormEvent } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import { hardwareApi } from "../services/hardware-api";
import { safeExternalUrl } from "../schemas/hardware";
import type { DealComment, DealPost } from "../types/hardware";
import { DealPostForm, DealReportForm } from "./deal-form";
import { button, input, ovalPrimaryButton, subtleButton, HardwareDialog, HardwareEmpty, HardwareError, HardwareLoading, HardwarePagination } from "./hardware-ui";

export function DealFacts({ post }: { post: DealPost }) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const url = post.sourceUrl ? safeExternalUrl(post.sourceUrl) : undefined;
  const money = (value: number) => format.number(value, { style: "currency", currency: post.currency ?? "TRY" });
  return <div className="space-y-2 text-sm">
    {post.newPrice !== null || post.oldPrice !== null ? <div className="flex flex-wrap items-baseline gap-x-3">
      {post.newPrice !== null ? <strong className="font-display text-xl">{money(post.newPrice)}</strong> : null}
      {post.oldPrice !== null ? <del className="text-text-secondary">{money(post.oldPrice)}</del> : null}
      <span className="text-xs text-text-secondary">{t("deals.unverified")}</span>
    </div> : null}
    <p className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-text-secondary">
      {post.sourceName ? <span>{t("campaigns.source")}: {post.sourceName}</span> : null}
      {post.endsAt ? <span className={post.expired ? "text-warning" : undefined}>{post.expired ? t("deals.expired") : t("deals.endsAt", { date: format.dateTime(new Date(post.endsAt), { dateStyle: "medium", timeStyle: "short" }) })}</span> : null}
    </p>
    {post.sourceUrl ? url
      ? <a className={button} href={url} rel="nofollow ugc noopener noreferrer" target="_blank">{t("campaigns.visitSource")}</a>
      : <p className="text-warning">{t("campaigns.unsafeUrl")}</p> : null}
  </div>;
}

function CommentItem({ postId, comment, onChanged, onReply, onReport }: { postId: string; comment: DealComment; onChanged: () => void; onReply?: (id: string) => void; onReport: (id: string) => void }) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const mutation = useHardwareMutation(onChanged);
  const [confirm, setConfirm] = useState(false);
  return <li className="space-y-2">
    <div className="rounded-control border border-border bg-surface-elevated p-3">
      {comment.deleted || comment.body === null
        ? <p className="text-sm italic text-text-secondary">{t("deals.comments.deleted")}</p>
        : <p className="whitespace-pre-wrap break-words text-sm leading-6">{comment.body}</p>}
      <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-text-secondary">
        <time dateTime={comment.createdAt}>{format.dateTime(new Date(comment.createdAt), { dateStyle: "medium", timeStyle: "short" })}</time>
        {!comment.deleted && onReply ? <button type="button" className="min-h-8 underline" onClick={() => onReply(comment.id)}>{t("deals.comments.reply")}</button> : null}
        {!comment.deleted && comment.mine ? <button type="button" className="min-h-8 underline" onClick={() => setConfirm(true)}>{t("common.delete")}</button> : null}
        {!comment.deleted && !comment.mine ? <button type="button" className="min-h-8 underline" onClick={() => onReport(comment.id)}>{t("deals.report.action")}</button> : null}
      </div>
      <HardwareError error={mutation.error} />
    </div>
    {comment.replies.length ? <ul className="ms-4 space-y-2 border-s border-border ps-3">
      {comment.replies.map((reply) => <CommentItem key={reply.id} postId={postId} comment={reply} onChanged={onChanged} onReport={onReport} />)}
    </ul> : null}
    {confirm ? <ConfirmDialog tone="danger" title={t("deals.comments.deleteTitle")} description={t("deals.comments.deleteDescription")}
      confirmLabel={t(mutation.pending ? "common.deleting" : "common.confirmDelete")} cancelLabel={t("common.cancel")} busy={mutation.pending}
      onCancel={() => setConfirm(false)}
      onConfirm={async () => { await mutation.run(() => hardwareApi.deleteDealComment(postId, comment)); setConfirm(false); }} /> : null}
  </li>;
}

function Comments({ postId, onCountChanged }: { postId: string; onCountChanged: () => void }) {
  const t = useTranslations("Hardware");
  const [page, setPage] = useState(0);
  const [replyTo, setReplyTo] = useState<string>();
  const [reporting, setReporting] = useState<string>();
  const result = useHardwareQuery(`deal-comments:${postId}:${page}`, (signal) => hardwareApi.dealComments(postId, page, signal));
  const changed = () => { result.reload(); onCountChanged(); };
  const mutation = useHardwareMutation(changed);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const body = String(new FormData(form).get("body") ?? "").trim();
    if (!body) return;
    const created = await mutation.run(() => hardwareApi.createDealComment(postId, { body, ...(replyTo ? { parentId: replyTo } : {}) }));
    if (created) { form.reset(); setReplyTo(undefined); }
  }
  return <section className="space-y-3" aria-labelledby={`comments-${postId}`}>
    <h3 id={`comments-${postId}`} className="font-display text-lg font-semibold">{t("deals.comments.title")}</h3>
    {result.loading && !result.data ? <HardwareLoading /> : null}
    <HardwareError error={result.error} retry={result.reload} />
    {result.data?.items.length === 0 ? <HardwareEmpty title={t("deals.comments.emptyTitle")} description={t("deals.comments.emptyDescription")} /> : null}
    <ul className="space-y-3">
      {result.data?.items.map((comment) => <CommentItem key={comment.id} postId={postId} comment={comment} onChanged={changed} onReply={setReplyTo} onReport={setReporting} />)}
    </ul>
    {result.data ? <HardwarePagination page={page} totalPages={result.data.totalPages} onPage={setPage} /> : null}
    <form className="space-y-2" onSubmit={submit}>
      {replyTo ? <p className="text-xs text-text-secondary">{t("deals.comments.replying")} <button type="button" className="underline" onClick={() => setReplyTo(undefined)}>{t("common.cancel")}</button></p> : null}
      <label htmlFor={`new-comment-${postId}`} className="block text-sm font-medium">{t("deals.comments.write")}</label>
      <textarea id={`new-comment-${postId}`} name="body" required maxLength={2000} rows={3} className={`${input} resize-y`} disabled={mutation.pending} />
      <HardwareError error={mutation.error} messages={{
        409: { title: t("deals.comments.limitTitle"), description: t("deals.comments.limitDescription") },
        429: { title: t("deals.errors.limitTitle"), description: t("deals.errors.limitDescription") }
      }} />
      <div className="flex justify-end"><button className={ovalPrimaryButton} disabled={mutation.pending}>{t("deals.comments.send")}</button></div>
    </form>
    {reporting ? <DealReportForm postId={postId} commentId={reporting} onClose={() => setReporting(undefined)} /> : null}
  </section>;
}

/** Gönderi detayı: oy, yorumlar, rapor, düzenle/sil. Her işlem sonrası liste `onChanged` ile yenilenir. */
export function DealDetail({ postId, onClose, onChanged }: { postId: string; onClose: () => void; onChanged: () => void }) {
  const t = useTranslations("Hardware");
  const result = useHardwareQuery(`deal:${postId}`, (signal) => hardwareApi.dealPost(postId, signal));
  const [editing, setEditing] = useState(false);
  const [reporting, setReporting] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const refresh = () => { result.reload(); onChanged(); };
  const vote = useHardwareMutation(refresh);
  const remove = useHardwareMutation();
  const post = result.data;
  return <HardwareDialog title={post?.title ?? t("deals.detail")} onClose={onClose} wide>
    {result.loading && !post ? <HardwareLoading /> : null}
    <HardwareError error={result.error} retry={result.reload} messages={{ 404: { title: t("deals.errors.goneTitle"), description: t("deals.errors.goneDescription") } }} />
    {post ? <div className="space-y-5">
      <p className="text-xs text-text-secondary">{t(`deals.categories.${post.category}`)}</p>
      <p className="whitespace-pre-wrap break-words text-sm leading-6">{post.body}</p>
      <DealFacts post={post} />
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" className={post.viewerVoted ? ovalPrimaryButton : subtleButton} aria-pressed={post.viewerVoted} disabled={post.mine || vote.pending}
          title={post.mine ? t("deals.voteOwn") : undefined}
          onClick={() => vote.run(() => post.viewerVoted ? hardwareApi.unvoteDealPost(post.id) : hardwareApi.voteDealPost(post.id))}>
          <Icon name="chevron" className="size-4 -rotate-180" />{t("deals.upvote", { count: post.upvoteCount })}
        </button>
        {post.mine ? <>
          <button type="button" className={button} onClick={() => setEditing(true)}>{t("common.edit")}</button>
          <button type="button" className={button} onClick={() => setDeleting(true)}>{t("common.delete")}</button>
        </> : <button type="button" className={button} onClick={() => setReporting(true)}>{t("deals.report.action")}</button>}
      </div>
      <HardwareError error={vote.error} />
      <Comments postId={post.id} onCountChanged={refresh} />
    </div> : null}
    {editing && post ? <DealPostForm post={post} onClose={() => setEditing(false)} onSaved={refresh} /> : null}
    {reporting ? <DealReportForm postId={postId} onClose={() => setReporting(false)} /> : null}
    {deleting && post ? <ConfirmDialog tone="danger" title={t("deals.deleteTitle")} description={t("deals.deleteDescription")}
      confirmLabel={t(remove.pending ? "common.deleting" : "common.confirmDelete")} cancelLabel={t("common.cancel")} busy={remove.pending}
      onCancel={() => setDeleting(false)}
      onConfirm={async () => { const done = await remove.run(async () => { await hardwareApi.deleteDealPost(post); return true; }); if (done) { onChanged(); onClose(); } else setDeleting(false); }}>
      <HardwareError error={remove.error} messages={{ 409: { title: t("deals.errors.conflictTitle"), description: t("deals.errors.staleDescription") } }} />
    </ConfirmDialog> : null}
  </HardwareDialog>;
}
