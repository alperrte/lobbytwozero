"use client";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import { useAuthorProfiles } from "@/features/user/hooks/use-author-profiles";
import { hardwareApi } from "../services/hardware-api";
import { safeExternalUrl } from "../schemas/hardware";
import { dealDiscountPercent, hasDealPrice } from "../services/deal-price";
import { AuthorByline, type AuthorProfile } from "@/shared/components/ui/author-byline";
import { DealSourceLink } from "./deal-card";
import { DealImage } from "./deal-image";
import { DealVoteControl, useDealVote } from "./deal-vote";
import type { DealComment, DealPost } from "../types/hardware";
import { DealReportForm } from "./deal-form";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { ovalButton, ovalPrimaryButton, ovalTextarea, HardwareDialog, HardwareError, HardwareLoading, HardwarePagination } from "./hardware-ui";

const chip = "inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold";
const quiet = ovalButtonClass({ variant: "quiet", size: "compact" });

function QuietButton({ icon, label, onClick, expanded }: { icon: IconName; label: string; onClick: () => void; expanded?: boolean }) {
  return <button type="button" className={quiet} aria-expanded={expanded} onClick={onClick}><Icon name={icon} className="size-4" />{label}</button>;
}

/** Fiyat bloğu: yeni fiyat, üstü çizili eski fiyat ve yalnız hesaplanabiliyorsa indirim oranı. */
function DealPrice({ post }: { post: DealPost }) {
  const t = useTranslations("Hardware.deals");
  const format = useFormatter();
  if (!hasDealPrice(post)) return null;
  const money = (value: number) => format.number(value, { style: "currency", currency: post.currency ?? "TRY" });
  const discount = dealDiscountPercent(post);
  return <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
    {post.newPrice !== null && post.newPrice > 0 ? <strong className="font-display text-4xl font-bold tracking-tight tabular-nums">{money(post.newPrice)}</strong> : null}
    {post.oldPrice !== null && post.oldPrice > 0 ? <del className="text-lg text-text-secondary tabular-nums">{money(post.oldPrice)}</del> : null}
    {discount !== undefined ? <span className="rounded-full bg-primary px-2.5 py-1 text-sm font-semibold text-primary-foreground">{t("discount", { percent: discount })}</span> : null}
  </div>;
}

/** Gönderi: solda kapak ve altında oylar, sağda başlık/fiyat/bitiş/kaynak, altında açıklama ve işlemler. */
function DealPostArticle({ post, onReport, onDelete }: { post: DealPost; onReport: () => void; onDelete: () => void }) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const vote = useDealVote(post);
  const [zoomed, setZoomed] = useState(false);
  const url = post.sourceUrl ? safeExternalUrl(post.sourceUrl) : undefined;
  const date = (value: string) => format.dateTime(new Date(value), { dateStyle: "long", timeStyle: "short" });
  return <article className="overflow-hidden rounded-float border border-border bg-surface">
    <div className="grid @3xl:grid-cols-[minmax(0,11fr)_minmax(0,9fr)]">
      <div className="flex flex-col border-b border-border bg-surface-elevated @3xl:border-b-0 @3xl:border-e">
        <div className="flex flex-1 items-center">
        {post.image
          ? <button type="button" className="block w-full cursor-zoom-in focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus" aria-label={t("deals.image.enlarge")} onClick={() => setZoomed(true)}><DealImage post={post} priority /></button>
          : <DealImage post={post} />}
        </div>
        <div className="border-t border-border bg-surface p-3"><DealVoteControl vote={vote} own={post.mine} /></div>
      </div>
      <div className="flex min-w-0 flex-col gap-5 p-5 sm:p-7">
        <div className="space-y-3">
          <p className="flex flex-wrap items-center gap-2">
            <span className={`${chip} border-control-border text-text-primary`}>{t(`deals.categories.${post.category}`)}</span>
            {post.mine ? <span className={`${chip} border-border text-text-secondary`}>{t("deals.mine")}</span> : null}
            {post.expired ? <span className={`${chip} border-warning text-warning`}>{t("deals.expired")}</span> : null}
          </p>
          <h1 className="break-words font-display text-2xl font-bold leading-tight sm:text-3xl">{post.title}</h1>
          <p className="text-sm text-text-secondary"><time dateTime={post.createdAt}>{t("deals.sharedAt", { date: date(post.createdAt) })}</time></p>
        </div>
        <DealPrice post={post} />
        {post.endsAt ? <p className={`flex items-center gap-2 text-sm ${post.expired ? "text-warning" : "text-text-primary"}`}>
          <Icon name="clock" className="size-4 shrink-0" />{t(post.expired ? "deals.endedAt" : "deals.endsAt", { date: date(post.endsAt) })}
        </p> : null}
        {post.sourceUrl ? <div className="mt-auto">
          {url ? <DealSourceLink url={url} variant="primary" size="default" className="w-full" /> : <p className="text-sm text-warning">{t("campaigns.unsafeUrl")}</p>}
        </div> : null}
      </div>
    </div>
    <section className="border-t border-border p-5 sm:p-7" aria-labelledby={`deal-body-${post.id}`}>
      <h2 id={`deal-body-${post.id}`} className="font-display text-lg font-semibold">{t("deals.bodyTitle")}</h2>
      <p className="mt-3 max-w-[75ch] whitespace-pre-wrap break-words text-base leading-7">{post.body}</p>
    </section>
    <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border px-3 py-2 sm:px-5">
      <a href="#yorumlar" className={quiet}><Icon name="message" className="size-4" />{t("deals.commentCount", { count: post.commentCount })}</a>
      <div className="flex flex-wrap items-center gap-1">
        {post.mine ? <>
          <Link className={quiet} href={{ pathname: "/hardware/campaigns/[dealId]/edit", params: { dealId: post.id } }}><Icon name="pencil" className="size-4" />{t("common.edit")}</Link>
          <QuietButton icon="trash" label={t("common.delete")} onClick={onDelete} />
        </> : <QuietButton icon="ban" label={t("deals.report.action")} onClick={onReport} />}
      </div>
    </div>
    {vote.error ? <div className="border-t border-border p-5"><HardwareError error={vote.error} /></div> : null}
    {zoomed && post.image ? <HardwareDialog title={post.title} onClose={() => setZoomed(false)} wide>
      <DealImage post={post} className="max-h-[70vh] rounded-panel" />
    </HardwareDialog> : null}
  </article>;
}

/** Yorum yazma kutusu; `parentId` verilirse o yorumun altında yanıt olarak açılır. */
function CommentComposer({ postId, parentId, onChanged, onClose }: { postId: string; parentId?: string; onChanged: () => void; onClose?: () => void }) {
  const t = useTranslations("Hardware");
  const mutation = useHardwareMutation(onChanged);
  const field = useRef<HTMLTextAreaElement>(null);
  const fieldId = `comment-${parentId ?? postId}`;
  useEffect(() => { if (parentId) field.current?.focus(); }, [parentId]);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const body = String(new FormData(form).get("body") ?? "").trim();
    if (!body) return;
    const created = await mutation.run(() => hardwareApi.createDealComment(postId, { body, ...(parentId ? { parentId } : {}) }));
    if (created) { form.reset(); onClose?.(); }
  }
  return <form className="space-y-3" onSubmit={submit}>
    <label htmlFor={fieldId} className={parentId ? "block text-sm font-medium" : "sr-only"}>{t(parentId ? "deals.comments.writeReply" : "deals.comments.write")}</label>
    <textarea ref={field} id={fieldId} name="body" required maxLength={2000} rows={3} placeholder={t(parentId ? "deals.comments.replyPlaceholder" : "deals.comments.placeholder")} className={ovalTextarea} disabled={mutation.pending} />
    <HardwareError error={mutation.error} messages={{
      409: { title: t("deals.comments.limitTitle"), description: t("deals.comments.limitDescription") },
      429: { title: t("deals.errors.limitTitle"), description: t("deals.errors.limitDescription") }
    }} />
    <div className="flex flex-wrap justify-end gap-2">
      {onClose ? <button type="button" className={ovalButton} disabled={mutation.pending} onClick={onClose}>{t("common.cancel")}</button> : null}
      <button className={ovalPrimaryButton} disabled={mutation.pending}><Icon name="send" className="size-4" />{t("deals.comments.send")}</button>
    </div>
  </form>;
}

type Authors = { profiles: ReadonlyMap<string, AuthorProfile>; resolved: boolean };
type CommentProps = { postId: string; comment: DealComment; authors: Authors; reply?: boolean; replying?: boolean; onChanged: () => void; onReply?: (id: string | undefined) => void; onReport: (id: string) => void };

/** Silinmiş yorumda yazar gösterilmez; kimliği olmayan ya da çözülemeyen yazar için `AuthorByline` nötr yedeği çizer. */
function CommentItem({ postId, comment, authors, reply = false, replying = false, onChanged, onReply, onReport }: CommentProps) {
  const authorText = useTranslations("Hardware.author");
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const mutation = useHardwareMutation(onChanged);
  const [confirm, setConfirm] = useState(false);
  const gone = comment.deleted || comment.body === null;
  return <li className={reply ? "" : "px-5 py-5 sm:px-7"}>
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2 text-xs text-text-secondary">
      {gone ? null : <AuthorByline unavailableLabel={authorText("unavailable")} profile={comment.authorId ? authors.profiles.get(comment.authorId.toLowerCase()) : undefined} resolved={authors.resolved} own={comment.mine} />}
      {comment.mine && !gone ? <span className={`${chip} border-border text-text-secondary`}>{t("deals.comments.mine")}</span> : null}
      <time dateTime={comment.createdAt}>{format.dateTime(new Date(comment.createdAt), { dateStyle: "medium", timeStyle: "short" })}</time>
    </div>
    <p className={`mt-2 max-w-[75ch] whitespace-pre-wrap break-words text-sm leading-6 ${gone ? "italic text-text-secondary" : ""}`}>{gone ? t("deals.comments.deleted") : comment.body}</p>
    {gone ? null : <div className="-ms-3 mt-1 flex flex-wrap items-center gap-1">
      {onReply ? <QuietButton icon="reply" label={t("deals.comments.reply")} expanded={replying} onClick={() => onReply(replying ? undefined : comment.id)} /> : null}
      {comment.mine ? <QuietButton icon="trash" label={t("common.delete")} onClick={() => setConfirm(true)} />
        : <QuietButton icon="ban" label={t("deals.report.action")} onClick={() => onReport(comment.id)} />}
    </div>}
    <HardwareError error={mutation.error} />
    {replying ? <div className="mt-3 border-s-2 border-primary ps-4">
      <CommentComposer postId={postId} parentId={comment.id} onChanged={onChanged} onClose={() => onReply?.(undefined)} />
    </div> : null}
    {comment.replies.length ? <ul className="mt-4 space-y-5 border-s-2 border-border ps-4 sm:ps-6">
      {comment.replies.map((item) => <CommentItem key={item.id} postId={postId} comment={item} authors={authors} reply onChanged={onChanged} onReport={onReport} />)}
    </ul> : null}
    {confirm ? <ConfirmDialog tone="danger" title={t("deals.comments.deleteTitle")} description={t("deals.comments.deleteDescription")}
      confirmLabel={t(mutation.pending ? "common.deleting" : "common.confirmDelete")} cancelLabel={t("common.cancel")} busy={mutation.pending}
      onCancel={() => setConfirm(false)}
      onConfirm={async () => { await mutation.run(() => hardwareApi.deleteDealComment(postId, comment)); setConfirm(false); }} /> : null}
  </li>;
}

function Comments({ postId, count, onCountChanged }: { postId: string; count: number; onCountChanged: () => void }) {
  const t = useTranslations("Hardware");
  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [replyTo, setReplyTo] = useState<string>();
  const [reporting, setReporting] = useState<string>();
  // Yenilemede eski liste ekranda kalır; yazılan yanıt kutusu ve kaydırma konumu bozulmaz.
  const result = useHardwareQuery(`deal-comments:${postId}:${page}:${revision}`, (signal) => hardwareApi.dealComments(postId, page, signal), true, `deal-comments:${postId}`);
  // Sayfadaki yorum ve yanıt yazarları tek toplu istekle çözülür.
  const authors = useAuthorProfiles(result.data?.items.flatMap((comment) => [comment.authorId, ...comment.replies.map((item) => item.authorId)]) ?? []);
  const changed = () => { setRevision((value) => value + 1); onCountChanged(); };
  return <section id="yorumlar" className="scroll-mt-24 overflow-hidden rounded-float border border-border bg-surface" aria-labelledby={`comments-${postId}`}>
    <div className="space-y-4 p-5 sm:p-7">
      <h2 id={`comments-${postId}`} className="flex items-baseline gap-2 font-display text-xl font-semibold">{t("deals.comments.title")}<span className="text-base font-normal text-text-secondary tabular-nums">{count}</span></h2>
      <CommentComposer postId={postId} onChanged={changed} />
    </div>
    {result.loading && !result.data ? <div className="border-t border-border p-5 sm:p-7"><HardwareLoading /></div> : null}
    {result.error ? <div className="border-t border-border p-5 sm:p-7"><HardwareError error={result.error} retry={result.reload} /></div> : null}
    {result.data?.items.length === 0 ? <div className="border-t border-border px-5 py-8 text-center sm:px-7">
      <p className="font-medium">{t("deals.comments.emptyTitle")}</p>
      <p className="mt-1 text-sm text-text-secondary">{t("deals.comments.emptyDescription")}</p>
    </div> : null}
    {result.data?.items.length ? <ul className="divide-y divide-border border-t border-border">
      {result.data.items.map((comment) => <CommentItem key={comment.id} postId={postId} comment={comment} authors={authors} replying={replyTo === comment.id} onChanged={changed} onReply={setReplyTo} onReport={setReporting} />)}
    </ul> : null}
    {result.data && result.data.totalPages > 1 ? <div className="border-t border-border px-5 pb-5 sm:px-7"><HardwarePagination page={page} totalPages={result.data.totalPages} onPage={setPage} /></div> : null}
    {reporting ? <DealReportForm postId={postId} commentId={reporting} onClose={() => setReporting(undefined)} /> : null}
  </section>;
}

/** Gönderi detayı: popup değil tam sayfa. Üstte kampanya, altta yorum yazma kutusu ve yorumlar. */
export function DealDetailScreen({ postId }: { postId: string }) {
  const t = useTranslations("Hardware");
  const router = useRouter();
  const result = useHardwareQuery(`deal:${postId}`, (signal) => hardwareApi.dealPost(postId, signal));
  const [fresh, setFresh] = useState<DealPost>();
  const [reporting, setReporting] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const remove = useHardwareMutation();
  const post = fresh?.id === postId ? fresh : result.data;
  /** Yorum sayısı sessizce tazelenir; sayfa yükleniyor durumuna düşmez. Başarısız olursa eski sayı kalır. */
  function refresh() {
    hardwareApi.dealPost(postId).then(setFresh, () => undefined);
  }
  return <div className="@container min-w-0 space-y-5">
    <nav aria-label={t("common.breadcrumb")} className="flex flex-wrap items-center gap-2 text-sm text-text-secondary">
      <Link className="hover:text-text-primary" href="/hardware">{t("catalog.title")}</Link>
      <span aria-hidden="true">/</span>
      <Link className="hover:text-text-primary" href="/hardware/campaigns">{t("campaigns.title")}</Link>
      <span aria-hidden="true">/</span>
      <span aria-current="page" className="min-w-0 truncate text-text-primary">{post?.title ?? t("deals.detail")}</span>
    </nav>
    {/* Gönderi başlığı gelmeden (yükleniyor, hata, oturum gerekli) sayfa yine tek h1 taşır. */}
    {post ? null : <h1 className="sr-only">{t("deals.detail")}</h1>}
    {result.loading && !post ? <HardwareLoading /> : null}
    {post ? null : <HardwareError error={result.error} retry={result.reload} messages={{ 404: { title: t("deals.errors.goneTitle"), description: t("deals.errors.goneDescription") } }} />}
    {post ? <>
      <DealPostArticle post={post} onReport={() => setReporting(true)} onDelete={() => setDeleting(true)} />
      <Comments postId={post.id} count={post.commentCount} onCountChanged={refresh} />
    </> : null}
    {reporting ? <DealReportForm postId={postId} onClose={() => setReporting(false)} /> : null}
    {deleting && post ? <ConfirmDialog tone="danger" title={t("deals.deleteTitle")} description={t("deals.deleteDescription")}
      confirmLabel={t(remove.pending ? "common.deleting" : "common.confirmDelete")} cancelLabel={t("common.cancel")} busy={remove.pending}
      onCancel={() => setDeleting(false)}
      onConfirm={async () => { const done = await remove.run(async () => { await hardwareApi.deleteDealPost(post); return true; }); if (done) router.push("/hardware/campaigns"); }}>
      <HardwareError error={remove.error} messages={{ 409: { title: t("deals.errors.conflictTitle"), description: t("deals.errors.staleDescription") } }} />
    </ConfirmDialog> : null}
  </div>;
}
