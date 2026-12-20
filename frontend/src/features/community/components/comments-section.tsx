"use client";

import { panelSurfaceClass } from "@/shared/components/ui/styles";
import { useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useAuthors } from "../hooks/use-directory";
import { useLoginRedirect } from "../hooks/use-login-redirect";
import { usePagedList } from "../hooks/use-paged-list";
import { useResource } from "../hooks/use-resource";
import type { Viewer } from "../hooks/use-viewer";
import { loadCommentChain } from "../services/comment-chain";
import { createComment, deleteComment, fetchComments, fetchReplies, updateComment } from "../services/community-api";
import { statusOf } from "../services/community-errors";
import { LIMITS, validateText } from "../schemas/community.schema";
import type { CommentView } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import {
  actionClass,
  ActionError,
  buttonClass,
  ConfirmDialog,
  EmptyBlock,
  ErrorBlock,
  FieldError,
  inputClass,
  LoadMore,
  LoadingBlock,
  primaryButtonClass
} from "./community-ui";
import { AuthorLine } from "./post-parts";
import { ReportDialog, type ReportTarget } from "./report-dialog";

/** `usePagedList` dönüşü; yorum ve yanıt listeleri aynı tipi paylaşır. */
type CommentListState = ReturnType<typeof usePagedList<CommentView>>;

/** Bu derinliğe kadar yanıtlar soldan çizgi ve girintiyle gösterilir; daha derinde girinti artmaz (dar ekranda taşmasın). */
const MAX_INDENT_DEPTH = 3;

/**
 * Gönderi yorumları: üst düzey yorumlar eskiden yeniye (imleçli); yanıtlar istendiğinde ayrı uçtan yüklenir ve sınırsız
 * iç içe olabilir. Silinen yorum yanıtı varsa yer tutucu olarak kalır. Yorum beğenisi API'de yoktur ve gösterilmez.
 *
 * Veri akışı: `fetchComments` (imleçli, `usePagedList`) → yazar kartları toplu çözülür (`useAuthors`, misafirde istek yok).
 * Yeni yorum sonrası liste sürüyorsa (`hasMore`) baştan yüklenir, bitmişse sona eklenir; `onCountChange` kartın yorum
 * sayacını günceller. Yazma/düzenleme/silme/rapor için giriş gerekir (misafir girişe yönlendirilir); yetki sunucuda denetlenir.
 * `focusCommentId` doluysa bildirimdeki yorum ayrı blokta zinciriyle gösterilir.
 */
export function CommentsSection({
  postId,
  viewer,
  onCountChange,
  embedded = false,
  focusCommentId = null
}: {
  postId: string;
  viewer: Viewer;
  /** Gönderinin toplam yorum sayacına eklenecek fark (yeni yorum +1, silinen -1). */
  onCountChange: (delta: number) => void;
  /** Kartın altında açılan yorum bölümü: ayırıcı çizgi, küçük başlık ve kendi içinde kayan liste (detay sayfasında kapalı). */
  embedded?: boolean;
  /** Bildirimden gelen hedef yorum: zinciriyle en üstte gösterilir, görünür alana kaydırılır ve kısa süre vurgulanır. */
  focusCommentId?: string | null;
}) {
  const t = useTranslations("Community.comments");
  const headingId = useId();
  const list = usePagedList(`comments:${postId}`, (cursor, signal) => fetchComments(postId, cursor, signal));
  const author = useAuthors(
    list.items.map((comment) => comment.authorId),
    viewer.status === "authenticated"
  );

  return (
    <section aria-labelledby={headingId} className={embedded ? "mt-4 border-t border-border pt-4" : "mt-8"}>
      {embedded ? (
        <h3 id={headingId} className="mb-3 font-display text-base font-semibold text-text-primary">
          {t("title")}
        </h3>
      ) : (
        <h2 id={headingId} className="mb-4 font-display text-xl font-semibold text-text-primary">
          {t("title")}
        </h2>
      )}

      {focusCommentId ? (
        <FocusedComment key={focusCommentId} postId={postId} commentId={focusCommentId} viewer={viewer} onCountChange={onCountChange} />
      ) : null}

      <CommentComposer
        viewer={viewer}
        label={t("write")}
        submitLabel={t("send")}
        placeholder={t("placeholder")}
        submit={(body) => createComment(postId, body)}
        onCreated={(comment) => {
          onCountChange(1);
          if (list.hasMore) list.reload();
          else list.append(comment);
        }}
      />

      <div className={embedded ? "ltz-thin-scroll mt-4 max-h-[32rem] overflow-y-auto overscroll-contain pe-1" : "mt-5"}>
        {list.loading ? <LoadingBlock rows={2} /> : null}
        {list.error ? <ErrorBlock error={list.error} retry={list.reload} /> : null}
        {!list.loading && !list.error ? (
          list.items.length === 0 ? (
            <EmptyBlock title={t("emptyTitle")} description={t("emptyBody")} />
          ) : (
            <>
              <CommentThread list={list} postId={postId} viewer={viewer} resolveAuthor={author} onCountChange={onCountChange} depth={0} />
              <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
            </>
          )
        ) : null}
      </div>
    </section>
  );
}

/** Vurgunun görünür kaldığı süre; sonra yalnız normal yorum görünümü kalır. */
const HIGHLIGHT_MS = 4000;

/**
 * Bildirimden derin bağlantı (`?comment=`): hedef yorum ve yanıtsa üst yorum zinciri, tüm yorumların üstünde ayrı bir blokta
 * gösterilir. Hedef görünür alana kaydırılır, odaklanır ve kısa süre vurgulanır. Silinmiş yorum ve erişilemeyen yorum
 * (gizlenmiş, engelli, başka gönderiye ait ya da yok) ayrı ve açık mesajla bildirilir; erişim kararı sunucudadır.
 */
function FocusedComment({
  postId,
  commentId,
  viewer,
  onCountChange
}: {
  postId: string;
  commentId: string;
  viewer: Viewer;
  onCountChange: (delta: number) => void;
}) {
  const t = useTranslations("Community.comments.focus");
  const headingId = useId();
  const chain = useResource(viewer.status === "loading" ? null : `comment-focus:${postId}:${commentId}:${viewer.status}`, (signal) =>
    loadCommentChain(postId, commentId, signal)
  );
  const author = useAuthors(
    (chain.data ?? []).map((comment) => comment.authorId),
    viewer.status === "authenticated"
  );

  let body: ReactNode;
  if (chain.loading) {
    body = <LoadingBlock rows={1} />;
  } else if (chain.error) {
    body = statusOf(chain.error) === 404 || statusOf(chain.error) === 400 ? (
      <FocusNotice title={t("missingTitle")} description={t("missingBody")} />
    ) : (
      <ErrorBlock error={chain.error} retry={chain.reload} />
    );
  } else if (chain.data) {
    const items = chain.data;
    const target = items[items.length - 1] as CommentView;
    body =
      target.status === "DELETED" ? (
        <FocusNotice title={t("deletedTitle")} description={t("deletedBody")} />
      ) : (
        <FocusChain
          items={items}
          postId={postId}
          viewer={viewer}
          resolveAuthor={author}
          onCountChange={onCountChange}
          onItems={(next) => chain.set(next)}
        />
      );
  }

  return (
    <section aria-labelledby={headingId} className="mb-6 rounded-panel border border-border bg-surface-elevated/60 p-3 sm:p-4">
      <h3 id={headingId} className="mb-3 font-display text-base font-semibold text-text-primary">
        {t("title")}
      </h3>
      {body}
    </section>
  );
}

/** Odak bloğunda silinmiş/erişilemeyen yorum bildirimi. */
function FocusNotice({ title, description }: { title: string; description: string }) {
  return (
    <div role="status" className="rounded-control border border-warning/60 bg-warning/10 px-3 py-2.5 text-sm">
      <p className="font-semibold text-text-primary">{title}</p>
      <p className="mt-0.5 text-text-secondary">{description}</p>
    </div>
  );
}

/** Kökten hedefe zincir; her halka bir öncekinin yanıtıdır. Hedef halka vurgulanır. */
function FocusChain({
  items,
  postId,
  viewer,
  resolveAuthor,
  onCountChange,
  onItems
}: {
  items: CommentView[];
  postId: string;
  viewer: Viewer;
  resolveAuthor: ReturnType<typeof useAuthors>;
  onCountChange: (delta: number) => void;
  onItems: (items: CommentView[]) => void;
}) {
  const last = items.length - 1;
  const render = (index: number): ReactNode => {
    const comment = items[index] as CommentView;
    const item = (
      <CommentItem
        comment={comment}
        postId={postId}
        viewer={viewer}
        resolveAuthor={resolveAuthor}
        depth={index}
        onCountChange={onCountChange}
        onChange={(next) => onItems(items.map((current) => (current.id === comment.id ? next : current)))}
        onRemove={() =>
          onItems(items.map((current) => (current.id === comment.id ? { ...current, status: "DELETED", body: null, authorId: null } : current)))
        }
      />
    );
    return (
      <>
        {index === last ? <FocusTarget commentId={comment.id}>{item}</FocusTarget> : item}
        {index < last ? <div className="mt-3">{render(index + 1)}</div> : null}
      </>
    );
  };
  return <div>{render(0)}</div>;
}

/**
 * Hedef yorumu görünür alana kaydırır (hareket azaltma tercihinde animasyonsuz), odaklar ve `HIGHLIGHT_MS` boyunca çerçeveyle
 * vurgular. Yalnız bağlandığında bir kez çalışır.
 */
function FocusTarget({ commentId, children }: { commentId: string; children: ReactNode }) {
  const t = useTranslations("Community.comments.focus");
  const ref = useRef<HTMLDivElement>(null);
  const [active, setActive] = useState(true);

  useEffect(() => {
    const node = ref.current;
    if (!node) return;
    const reduce = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches ?? false;
    node.scrollIntoView?.({ block: "center", behavior: reduce ? "auto" : "smooth" });
    node.focus({ preventScroll: true });
    const timer = window.setTimeout(() => setActive(false), HIGHLIGHT_MS);
    return () => window.clearTimeout(timer);
  }, []);

  return (
    <div
      ref={ref}
      id={`comment-${commentId}`}
      tabIndex={-1}
      aria-label={t("targetLabel")}
      data-highlighted={active ? "true" : undefined}
      className={cn(
        "rounded-panel outline-none transition-shadow duration-700 motion-reduce:transition-none",
        active && "shadow-[0_0_0_2px_var(--color-primary)]"
      )}
    >
      {children}
    </div>
  );
}

type ThreadProps = {
  list: CommentListState;
  postId: string;
  viewer: Viewer;
  resolveAuthor: ReturnType<typeof useAuthors>;
  onCountChange: (delta: number) => void;
  depth: number;
  /** Yanıt listesinin sahibi olan üst yorum: silinen yanıt üst yorumun sayacını düşürür. */
  onChildRemoved?: () => void;
};

/**
 * Yorum listesi (üst düzey ya da bir yorumun yanıtları). Silinen yorum yanıtı varsa `placeholder` olarak kalır (içerik ve yazar
 * temizlenir), yoksa listeden çıkar; `onChildRemoved` üst yorumun yanıt sayacını düşürür.
 */
function CommentThread({ list, postId, viewer, resolveAuthor, onCountChange, depth, onChildRemoved }: ThreadProps) {
  return (
    <ul className={cn("space-y-3", depth > 0 && "mt-3")}>
      {list.items.map((comment) => (
        <li key={comment.id}>
          <CommentItem
            comment={comment}
            postId={postId}
            viewer={viewer}
            resolveAuthor={resolveAuthor}
            depth={depth}
            onCountChange={onCountChange}
            onChange={(next) => list.update(comment.id, () => next)}
            onRemove={(placeholder) => {
              onChildRemoved?.();
              if (placeholder) list.update(comment.id, (current) => ({ ...current, status: "DELETED", body: null, authorId: null }));
              else list.remove(comment.id);
            }}
          />
        </li>
      ))}
    </ul>
  );
}

/**
 * Tek yorum: yazar satırı, gövde, eylemler ve yanıtlar. Düzenle/Sil yalnız sahibine (silinmemiş yorumda), "Şikayet et" başkasına
 * gösterilir. Yanıtlar "N yanıtı göster" ile açılınca yüklenir (kapalıyken istek atılmaz); yeni yanıt yazılınca bölüm açılır.
 */
function CommentItem({
  comment,
  postId,
  viewer,
  resolveAuthor,
  depth,
  onChange,
  onRemove,
  onCountChange
}: {
  comment: CommentView;
  postId: string;
  viewer: Viewer;
  resolveAuthor: ReturnType<typeof useAuthors>;
  depth: number;
  onChange: (comment: CommentView) => void;
  onRemove: (placeholder: boolean) => void;
  onCountChange: (delta: number) => void;
}) {
  const t = useTranslations("Community.comments");
  const goLogin = useLoginRedirect();
  const [expanded, setExpanded] = useState(false);
  const [replying, setReplying] = useState(false);
  const [editing, setEditing] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [reportTarget, setReportTarget] = useState<ReportTarget | null>(null);

  // Kapalıyken ağ isteği atılmaz; açılınca anahtar değişir ve yanıtlar baştan yüklenir.
  const replies = usePagedList(expanded ? `replies:${comment.id}` : `replies:${comment.id}:closed`, (cursor, signal) =>
    expanded ? fetchReplies(comment.id, cursor, signal) : Promise.resolve({ items: [], nextCursor: null })
  );
  const replyAuthors = useAuthors(
    replies.items.map((reply) => reply.authorId),
    viewer.status === "authenticated"
  );

  const deleted = comment.status === "DELETED";
  const isOwner = viewer.accountId !== null && viewer.accountId === comment.authorId && !deleted;
  const guest = viewer.status !== "authenticated";
  const lookups = { author: resolveAuthor, game: () => null };

  const remove = useAction(async () => {
    await deleteComment(comment.id);
    setDeleteOpen(false);
    onCountChange(-1);
    onRemove(comment.replyCount > 0);
  });

  return (
    <div className={cn(depth > 0 && depth <= MAX_INDENT_DEPTH && "border-s-2 border-border ps-3 sm:ps-4")}>
      <div className={`${panelSurfaceClass} p-3.5 sm:p-4`}>
        {deleted ? (
          <p className="text-sm italic text-text-secondary">{t("deleted")}</p>
        ) : (
          <>
            <AuthorLine authorId={comment.authorId} lookups={lookups} createdAt={comment.createdAt} size="sm" trailing={comment.updatedAt !== comment.createdAt ? <span className="text-xs text-text-secondary">· {t("edited")}</span> : null} />
            {editing ? (
              <CommentEditor
                initial={comment.body ?? ""}
                onCancel={() => setEditing(false)}
                onSaved={(saved) => {
                  onChange({ ...comment, body: saved.body, updatedAt: saved.updatedAt });
                  setEditing(false);
                }}
                commentId={comment.id}
              />
            ) : (
              <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-6 text-text-primary [overflow-wrap:anywhere]">{comment.body}</p>
            )}
          </>
        )}

        {!deleted && !editing ? (
          <div className="mt-1 flex flex-wrap items-center gap-1">
            <button type="button" className={actionClass} aria-expanded={replying} onClick={() => (guest ? goLogin() : setReplying((value) => !value))}>
              <CommunityIcon name="reply" className="size-4" />
              {t("reply")}
            </button>
            {isOwner ? (
              <>
                <button type="button" className={actionClass} onClick={() => setEditing(true)}>
                  <CommunityIcon name="pencil" className="size-4" />
                  {t("edit")}
                </button>
                <button type="button" className={actionClass} onClick={() => setDeleteOpen(true)}>
                  <CommunityIcon name="trash" className="size-4" />
                  {t("delete")}
                </button>
              </>
            ) : (
              <button type="button" className={actionClass} onClick={() => (guest ? goLogin() : setReportTarget({ kind: "comment", id: comment.id }))}>
                <CommunityIcon name="flag" className="size-4" />
                {t("report")}
              </button>
            )}
          </div>
        ) : null}

        {replying ? (
          <div className="mt-2">
            <CommentComposer
              viewer={viewer}
              label={t("replyLabel")}
              submitLabel={t("sendReply")}
              placeholder={t("replyPlaceholder")}
              compact
              onCancel={() => setReplying(false)}
              submit={(body) => createComment(postId, body, comment.id)}
              onCreated={(created) => {
                onCountChange(1);
                onChange({ ...comment, replyCount: comment.replyCount + 1 });
                setReplying(false);
                if (expanded && !replies.hasMore) replies.append(created);
                else if (expanded) replies.reload();
                else setExpanded(true);
              }}
            />
          </div>
        ) : null}

        {comment.replyCount > 0 ? (
          <button
            type="button"
            className={cn(actionClass, "mt-1 text-brand-text")}
            aria-expanded={expanded}
            onClick={() => setExpanded((value) => !value)}
          >
            {expanded ? t("hideReplies") : t("showReplies", { count: comment.replyCount })}
          </button>
        ) : null}
      </div>

      {expanded ? (
        <div>
          {replies.loading ? <div className="mt-3"><LoadingBlock rows={1} /></div> : null}
          {replies.error ? <div className="mt-3"><ErrorBlock error={replies.error} retry={replies.reload} /></div> : null}
          {!replies.loading && !replies.error ? (
            <>
              <CommentThread
                list={replies}
                postId={postId}
                viewer={viewer}
                resolveAuthor={replyAuthors}
                onCountChange={onCountChange}
                depth={depth + 1}
                    onChildRemoved={() => onChange({ ...comment, replyCount: Math.max(0, comment.replyCount - 1) })}
              />
              <LoadMore hasMore={replies.hasMore} loading={replies.loadingMore} error={replies.moreError} onMore={replies.loadMore} />
            </>
          ) : null}
        </div>
      ) : null}

      <ReportDialog target={reportTarget} onClose={() => setReportTarget(null)} />
      <ConfirmDialog
        open={deleteOpen}
        title={t("deleteTitle")}
        description={t("deleteBody")}
        confirmLabel={t("delete")}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void remove.run()}
        onClose={() => {
          remove.clearError();
          setDeleteOpen(false);
        }}
      />
    </div>
  );
}

/**
 * Yorum / yanıt yazma formu. Misafire giriş çağrısı gösterir (oturum yükleniyorsa "yükleniyor"). Gönderimde metin kırpılır;
 * doğrulama `LIMITS.comment` (1000) ve `validateText` ile yapılır, hata gönderim denemesinden sonra gösterilir (`touched`).
 * Başarı yalnız sunucu 201 döndüğünde işlenir; alan temizlenir ve `onCreated` çağrılır. `compact` yanıt formunda daha kısa kutudur.
 */
export function CommentComposer({
  viewer,
  label,
  submitLabel,
  placeholder,
  compact = false,
  submit,
  onCreated,
  onCancel
}: {
  viewer: Viewer;
  label: string;
  submitLabel: string;
  placeholder: string;
  compact?: boolean;
  submit: (body: string) => Promise<CommentView>;
  onCreated: (comment: CommentView) => void;
  onCancel?: () => void;
}) {
  const t = useTranslations("Community");
  const id = useId();
  const goLogin = useLoginRedirect();
  const [body, setBody] = useState("");
  const [touched, setTouched] = useState(false);
  const send = useAction(submit);
  const issue = validateText(body, LIMITS.comment);

  if (viewer.status !== "authenticated") {
    return (
      <p className="rounded-control border border-border bg-surface px-4 py-3 text-sm text-text-secondary">
        {viewer.status === "loading" ? t("state.loading") : (
          <button type="button" onClick={goLogin} className="font-semibold text-brand-text underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
            {t("comments.loginPrompt")}
          </button>
        )}
      </p>
    );
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (issue) return;
    const result = await send.run(body.trim());
    if (result.ok) {
      setBody("");
      setTouched(false);
      onCreated(result.value);
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate className="space-y-2">
      <label htmlFor={`${id}-body`} className="block text-sm font-medium text-text-primary">
        {label}
      </label>
      <textarea
        id={`${id}-body`}
        rows={compact ? 2 : 3}
        value={body}
        maxLength={LIMITS.comment}
        onChange={(event) => setBody(event.target.value)}
        placeholder={placeholder}
        aria-invalid={touched && issue ? true : undefined}
        aria-describedby={touched && issue ? `${id}-error` : undefined}
        className={`${inputClass} resize-y`}
      />
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs tabular-nums text-text-secondary">{body.trim().length}/{LIMITS.comment}</p>
        <div className="flex gap-2">
          {onCancel ? (
            <button type="button" className={buttonClass} onClick={onCancel} disabled={send.pending}>
              {t("state.cancel")}
            </button>
          ) : null}
          <button type="submit" className={primaryButtonClass} disabled={send.pending}>
            <CommunityIcon name="send" className="size-4" />
            {send.pending ? t("state.working") : submitLabel}
          </button>
        </div>
      </div>
      {touched && issue ? <FieldError id={`${id}-error`}>{t(`form.error.${issue}`, { max: LIMITS.comment })}</FieldError> : null}
      <ActionError error={send.error} />
    </form>
  );
}

/** Satır içi yorum düzenleyici: aynı `LIMITS.comment` sınırı; hata yazarken hemen gösterilir, başarıda `onSaved` yeni gövdeyi verir. */
function CommentEditor({ commentId, initial, onSaved, onCancel }: { commentId: string; initial: string; onSaved: (comment: CommentView) => void; onCancel: () => void }) {
  const t = useTranslations("Community");
  const id = useId();
  const [body, setBody] = useState(initial);
  const save = useAction((text: string) => updateComment(commentId, text));
  const issue = validateText(body, LIMITS.comment);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (issue) return;
    const result = await save.run(body.trim());
    if (result.ok) onSaved(result.value);
  }

  return (
    <form onSubmit={onSubmit} noValidate className="mt-2 space-y-2">
      <label htmlFor={`${id}-body`} className="sr-only">
        {t("comments.edit")}
      </label>
      <textarea id={`${id}-body`} rows={3} value={body} maxLength={LIMITS.comment} onChange={(event) => setBody(event.target.value)} aria-invalid={issue ? true : undefined} aria-describedby={issue ? `${id}-error` : undefined} className={`${inputClass} resize-y`} />
      <p className="text-xs tabular-nums text-text-secondary">{body.trim().length}/{LIMITS.comment}</p>
      {issue ? <FieldError id={`${id}-error`}>{t(`form.error.${issue}`, { max: LIMITS.comment })}</FieldError> : null}
      <ActionError error={save.error} />
      <div className="flex justify-end gap-2">
        <button type="button" className={buttonClass} onClick={onCancel} disabled={save.pending}>
          {t("state.cancel")}
        </button>
        <button type="submit" className={primaryButtonClass} disabled={save.pending}>
          {save.pending ? t("state.working") : t("comments.save")}
        </button>
      </div>
    </form>
  );
}
