"use client";

import { useEffect, useId, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { usePathname, useSearchParams } from "next/navigation";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { useAuthors } from "../hooks/use-directory";
import { usePagedList } from "../hooks/use-paged-list";
import type { Viewer } from "../hooks/use-viewer";
import { TEXT_FORBIDDEN } from "../schemas/content.schema";
import { createComment, deleteComment, fetchComments, reportNewsComment } from "../services/content-api";
import type { NewsComment } from "../types/content.types";
import { ActionError, DateText, ErrorState, FieldError, LoadMore, loginHref, useAuthorLabel } from "./content-ui";
import { NewsReportDialog } from "./news-report-dialog";

/** content-service `ContentComment.MAX_BODY_LENGTH` ile aynı. */
const COMMENT_MAX = 2000;
/**
 * Metin kutusunun `maxLength` payı: kutu sınırın biraz ötesine yazılabilir ki aşım sessizce kesilmesin, "çok uzun" hatası
 * gösterilsin (sunucu yine `COMMENT_MAX`'ı uygular).
 */
const COMMENT_INPUT_SLACK = 50;

/** Yorum doğrulaması (sunucu `ContentComment` kurallarıyla aynı): boş, `COMMENT_MAX`'tan uzun ya da kontrol karakterli olamaz. */
export function commentIssue(body: string): "required" | "tooLong" | "control" | null {
  if (!body.trim()) return "required";
  if (body.trim().length > COMMENT_MAX) return "tooLong";
  if (TEXT_FORBIDDEN.test(body)) return "control";
  return null;
}

// Yorum metin kutusu (dikey olarak yeniden boyutlanabilir; hatalıyken çerçeve marka rengine döner).
const textareaClass =
  "min-h-24 w-full min-w-0 resize-y rounded-xl border border-control-border bg-background px-3.5 py-2.5 text-sm leading-6 text-text-primary placeholder:text-text-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:opacity-60 aria-invalid:border-primary";
// Oval düğmeler (yorum alanının eylemleri).
const pillPrimary = cn(buttonClass("primary", "sm"), "rounded-full px-4");
const pillGhost = cn(buttonClass("ghost", "sm"), "rounded-full");

/**
 * Haber yorumları (Topluluk yorum düzeniyle aynı akış): en eskiden yeniye, tek seviye yanıt (yanıta yanıt kök yorumun altına
 * yerleşir). Yazar kendi yorumunu, moderatör/yönetici herkesinkini silebilir; yanıtı olan silinmiş yorum metinsiz yer tutucu
 * olarak kalır. Sayaç yalnız sunucu yanıtıyla değişir. Bildirimden gelen `?comment=<id>` ilgili yorumu vurgular ve oraya kayar.
 */
export function NewsComments({
  contentId,
  viewer,
  interactive,
  onCountChange
}: {
  contentId: string;
  viewer: Viewer;
  /** Yalnız yayımlanmış haberde yorum yazılır. */
  interactive: boolean;
  /** Yorum sayısı: ilk sayfada sunucudaki değer, yeni yorumda başarılı yanıttan sonra +1. */
  onCountChange: (next: (count: number) => number) => void;
}) {
  const t = useTranslations("Content.comments");
  const pathname = usePathname();
  const params = useSearchParams();
  // Bildirimden gelen yorum kimliği: o yorum vurgulanır ve görünür alana kaydırılır.
  const focusId = params.get("comment");
  // Açık yanıt kutusunun kök yorumu, silme onayı bekleyen yorum ve raporlanan yorum kimliği (aynı anda biri açık olabilir).
  const [replyTo, setReplyTo] = useState<string | null>(null);
  const [deleting, setDeleting] = useState<NewsComment | null>(null);
  const [reporting, setReporting] = useState<string | null>(null);
  // Anahtar oturum durumunu da içerir: misafirden girişliye geçince liste (kişiye özel alanlarla) yeniden okunur.
  const list = usePagedList<NewsComment>(`comments:${contentId}:${viewer.status}`, async (cursor, signal) => {
    const page = await fetchComments(contentId, cursor, signal);
    // Yalnız ilk sayfa sayacı sunucudaki değerle eşitler; sonraki sayfalar sayacı değiştirmez.
    if (!cursor) onCountChange(() => page.commentCount);
    return page;
  });
  const authors = useAuthors(list.items.map((comment) => comment.authorId));
  const authorLabel = useAuthorLabel();
  const remove = useAction((commentId: string) => deleteComment(contentId, commentId));
  const signedIn = viewer.status === "authenticated";

  // Tek seviye yanıt: kök yorumlar ve her birinin yanıtları ayrı süzülür.
  const roots = list.items.filter((comment) => comment.parentId === null);
  const repliesOf = (rootId: string) => list.items.filter((comment) => comment.parentId === rootId);

  // Liste yüklenince bildirimle gelinen yoruma kaydırılır (yorum henüz çizilmemişse hiçbir şey yapılmaz).
  useEffect(() => {
    if (!focusId || list.loading) return;
    document.getElementById(`comment-${focusId}`)?.scrollIntoView({ block: "center" });
  }, [focusId, list.loading]);

  /** Yeni yorum sunucuda kabul edildi: listeye eklenir, sayaç artar, yanıt kutusu kapanır. */
  function added(comment: NewsComment) {
    list.append(comment);
    onCountChange((count) => count + 1);
    setReplyTo(null);
  }

  async function confirmDelete() {
    if (!deleting) return;
    const result = await remove.run(deleting.id);
    if (!result.ok) return;
    // Silinen yorum sunucuda yer tutucu olabilir (yanıtı varsa); güncel hâl için liste yeniden okunur.
    setDeleting(null);
    list.reload();
  }

  /**
   * Tek yorum satırı. Silinmiş/kaldırılmış yorum metinsiz yer tutucudur. Silme düğmesi kendi yorumunda "Sil", başkasında
   * (moderatör/yönetici) "Kaldır" yazar; bu yalnız arayüz ipucudur, asıl yetki sunucudadır. Yanıt yalnız kök yoruma verilir.
   */
  function renderComment(comment: NewsComment, isReply: boolean) {
    const visible = comment.status === "VISIBLE";
    const author = comment.authorId ? authors(comment.authorId) : null;
    const mine = visible && viewer.accountId !== null && comment.authorId === viewer.accountId;
    const canDelete = visible && (mine || viewer.canModerate);
    const highlighted = focusId === comment.id;
    return (
      <div
        id={`comment-${comment.id}`}
        className={cn("flex gap-3 rounded-xl p-2 transition-colors", highlighted && "bg-primary/8 ring-1 ring-primary/40", isReply && "ms-6 sm:ms-11")}
      >
        {visible && comment.authorId ? (
          <Avatar seed={comment.authorId} imageUrl={author?.state === "found" ? author.value.avatarUrl : null} size="sm" />
        ) : (
          <span aria-hidden="true" className="size-8 shrink-0 rounded-full bg-surface-elevated" />
        )}
        <div className="min-w-0 flex-1">
          <p className="flex flex-wrap items-center gap-x-2 text-xs text-text-secondary">
            <span className="font-semibold text-text-primary">{visible && author ? authorLabel(author) : t(comment.status === "REMOVED" ? "removedAuthor" : "deletedAuthor")}</span>
            <DateText value={comment.createdAt} />
          </p>
          {visible ? (
            <p className="mt-1 whitespace-pre-wrap break-words [overflow-wrap:anywhere] text-sm leading-6 text-text-primary">{comment.body}</p>
          ) : (
            <p className="mt-1 text-sm italic text-text-secondary">{t(comment.status === "REMOVED" ? "removed" : "deleted")}</p>
          )}
          {visible ? (
            <div className="mt-1 flex flex-wrap items-center gap-1">
              {interactive && signedIn && !isReply ? (
                <button
                  type="button"
                  className={pillGhost}
                  aria-expanded={replyTo === comment.id}
                  onClick={() => setReplyTo((current) => (current === comment.id ? null : comment.id))}
                >
                  {t("reply")}
                </button>
              ) : null}
              {canDelete ? (
                <button type="button" className={pillGhost} onClick={() => setDeleting(comment)}>
                  {mine ? t("delete") : t("moderatorRemove")}
                </button>
              ) : null}
              {interactive && signedIn && !mine ? (
                <button type="button" className={pillGhost} onClick={() => setReporting(comment.id)}>
                  {t("report")}
                </button>
              ) : null}
            </div>
          ) : null}
        </div>
      </div>
    );
  }

  return (
    <section id="comments" aria-labelledby="news-comments-title" className="scroll-mt-24">
      <h2 id="news-comments-title" className="font-display text-lg font-semibold text-text-primary">
        {t("title")}
      </h2>

      {/* Yazma alanı: yayımlanmış içerikte ve oturumluysa form, misafirde giriş bağlantısı, yayımlanmamışta "kapalı" notu. */}
      {interactive ? (
        signedIn ? (
          <CommentForm contentId={contentId} parentId={null} onAdded={added} />
        ) : (
          <p className="mt-3 text-sm text-text-secondary">
            <Link href={loginHref(pathname)} className="font-semibold text-brand-text underline-offset-4 hover:underline">
              {t("signIn")}
            </Link>{" "}
            {t("signInHint")}
          </p>
        )
      ) : (
        <p className="mt-3 text-sm text-text-secondary">{t("closed")}</p>
      )}

      <div className="mt-5" aria-busy={list.loading}>
        {list.loading ? (
          <p role="status" className="text-sm text-text-secondary">
            {t("loading")}
          </p>
        ) : list.error ? (
          <ErrorState error={list.error} retry={list.reload} />
        ) : roots.length === 0 ? null : (
          <ul className="space-y-3">
            {roots.map((root) => (
              <li key={root.id} className="space-y-1">
                {renderComment(root, false)}
                {repliesOf(root.id).map((reply) => (
                  <div key={reply.id}>{renderComment(reply, true)}</div>
                ))}
                {replyTo === root.id && signedIn ? (
                  <div className="ms-6 sm:ms-11">
                    <CommentForm contentId={contentId} parentId={root.id} onAdded={added} onCancel={() => setReplyTo(null)} />
                  </div>
                ) : null}
              </li>
            ))}
          </ul>
        )}
        <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
      </div>

      {/* Rapor diyaloğu yorum için ayrı uçtan (`/comments/{id}/reports`) gider. */}
      <NewsReportDialog
        open={reporting !== null}
        title={t("reportTitle")}
        send={(reason, detail) => reportNewsComment(contentId, reporting ?? "", reason, detail)}
        onClose={() => setReporting(null)}
      />

      {deleting ? (
        <ConfirmDialog
          title={t("deleteTitle")}
          description={t("deleteDescription")}
          confirmLabel={remove.pending ? t("deleting") : t("deleteConfirm")}
          cancelLabel={t("cancel")}
          tone="danger"
          busy={remove.pending}
          onConfirm={confirmDelete}
          onCancel={() => {
            remove.clearError();
            setDeleting(null);
          }}
        >
          <ActionError error={remove.error} operation="comment" className="mt-3" />
        </ConfirmDialog>
      ) : null}
    </section>
  );
}

/**
 * Yorum ya da yanıt formu. Doğrulama sunucu kurallarıyla aynıdır (`commentIssue`); hata ilk gönderim denemesinden sonra gösterilir.
 * Gönderim tek uçuşludur; başarıda alan temizlenir ve sunucunun döndürdüğü yorum `onAdded` ile iletilir (iyimser ekleme yok).
 */
function CommentForm({
  contentId,
  parentId,
  onAdded,
  onCancel
}: {
  contentId: string;
  parentId: string | null;
  onAdded: (comment: NewsComment) => void;
  onCancel?: () => void;
}) {
  const t = useTranslations("Content.comments");
  const id = useId();
  const [body, setBody] = useState("");
  // `touched`: hata metni yalnız kullanıcı göndermeyi denedikten sonra görünür.
  const [touched, setTouched] = useState(false);
  const send = useAction((text: string) => createComment(contentId, text, parentId));
  const issue = commentIssue(body);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (issue) return;
    const result = await send.run(body.trim());
    if (result.ok) {
      setBody("");
      setTouched(false);
      onAdded(result.value);
    }
  }

  return (
    <form onSubmit={submit} noValidate className="mt-3 space-y-2">
      <label htmlFor={`${id}-body`} className="sr-only">
        {parentId ? t("replyLabel") : t("label")}
      </label>
      <textarea
        id={`${id}-body`}
        value={body}
        rows={parentId ? 2 : 3}
        maxLength={COMMENT_MAX + COMMENT_INPUT_SLACK}
        placeholder={parentId ? t("replyPlaceholder") : t("placeholder")}
        aria-invalid={touched && issue ? true : undefined}
        aria-describedby={touched && issue ? `${id}-error` : undefined}
        disabled={send.pending}
        onChange={(event) => setBody(event.target.value)}
        className={textareaClass}
      />
      {touched && issue ? <FieldError id={`${id}-error`}>{t(`issue.${issue}`, { max: COMMENT_MAX })}</FieldError> : null}
      <ActionError error={send.error} operation="comment" />
      <div className="flex flex-wrap items-center justify-end gap-2">
        <span className="me-auto text-xs tabular-nums text-text-secondary">
          {body.trim().length}/{COMMENT_MAX}
        </span>
        {onCancel ? (
          <button type="button" className={pillGhost} onClick={onCancel} disabled={send.pending}>
            {t("cancel")}
          </button>
        ) : null}
        <button type="submit" className={pillPrimary} disabled={send.pending}>
          {send.pending ? t("sending") : parentId ? t("sendReply") : t("send")}
        </button>
      </div>
    </form>
  );
}
