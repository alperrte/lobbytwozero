"use client";

import { useId, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAuthors, useGames } from "../hooks/use-directory";
import { usePostPublish } from "../hooks/use-post-publish";
import { useResource } from "../hooks/use-resource";
import { createPost, fetchForum } from "../services/community-api";
import { statusOf } from "../services/community-errors";
import { lastVisitedList } from "../services/feed-query";
import { isUuid } from "../services/post-query";
import { LIMITS, validateText, validateTitle } from "../schemas/community.schema";
import type { Forum } from "../types/community.types";
import { CommunityFrame } from "./community-frame";
import { CommunityIcon } from "./community-icons";
import { ActionError, BackToFeedLink, buttonClass, EmptyBlock, ErrorBlock, FieldError, inputClass, LoadingBlock, panel, primaryButtonClass } from "./community-ui";
import { GameCover } from "./game-picker";
import { ImagePicker, type LocalImage } from "./image-picker";
import { MediaCarousel, type MediaItem } from "./media-carousel";
import { PostContent } from "./post-content";
import { actionButtonClass, BodyField, FormSection } from "./post-form-screen";

/**
 * Forum konusu açma ekranı (topluluk gönderisi formundan ayrı). Forum adresten gelir ve değiştirilemez; bağlı oyunun adı ve
 * kapağı gösterilir. Alan sırası: konu başlığı (zorunlu, en çok 120), açıklama (zorunlu gövde), görseller (gönderiyle aynı
 * doğrulama ve yükleme akışı). "Konuyu yayınla" ortak onay modalını açar; istek yalnız onaydan sonra gider. Başarıda forumun
 * konu listesine dönülür. Konu, forumun oyununu sunucuda miras alır.
 */
export function ForumTopicFormScreen({ forumId }: { forumId: string }) {
  const t = useTranslations("Community");
  const session = useRequireSession();
  const valid = isUuid(forumId);
  const forum = useResource(valid ? `forum:${forumId}` : null, (signal) => fetchForum(forumId, signal));
  const status = statusOf(forum.error);

  if (!valid || status === 404 || status === 400) {
    return (
      <CommunityFrame title={t("topicForm.title")} headingHidden hideNav>
        <EmptyBlock title={t("forum.notFoundTitle")} description={t("forum.notFoundBody")}>
          <Link href="/community/forums" className={buttonClass}>
            {t("forum.back")}
          </Link>
        </EmptyBlock>
      </CommunityFrame>
    );
  }

  return (
    <CommunityFrame title={t("topicForm.title")} headingHidden hideNav>
      <BackToFeed />
      {forum.error && !forum.data ? <ErrorBlock error={forum.error} retry={forum.reload} /> : null}
      {session.status !== "authenticated" || (!forum.data && !forum.error) ? <LoadingBlock rows={2} /> : null}
      {session.status === "authenticated" && forum.data ? <TopicForm accountId={session.me.accountId} forum={forum.data} /> : null}
    </CommunityFrame>
  );
}

/** Ekranın üstünde büyük başlık yerine geri bağlantısı; akışın son kapsamı ve süzgeçleri korunur. */
function BackToFeed() {
  const [last] = useState(lastVisitedList);
  return <BackToFeedLink query={last?.kind === "feed" ? last.query : undefined} className="mb-3" />;
}

/** Konunun açılacağı forum ve bağlı oyunu: salt okunur bağlam kartı (forum seçimi bu ekranda değişmez). */
function ForumContext({ forum }: { forum: Forum }) {
  const t = useTranslations("Community");
  const game = useGames([forum.gameId]);
  const card = forum.gameId ? game(forum.gameId) : null;
  return (
    <div className="flex items-center gap-4 rounded-control border border-border bg-surface-elevated/60 p-3">
      {forum.gameId ? <GameCover url={card?.coverUrl ?? null} className="h-16 w-28 rounded-control" /> : null}
      <dl className="min-w-0 space-y-1.5 text-sm">
        <div className="flex flex-wrap items-baseline gap-x-2">
          <dt className="text-text-secondary">{t("topicForm.forumLabel")}</dt>
          <dd className="min-w-0 break-words font-display font-semibold text-text-primary">{forum.title}</dd>
        </div>
        <div className="flex flex-wrap items-baseline gap-x-2">
          <dt className="text-text-secondary">{t("topicForm.gameLabel")}</dt>
          <dd className="min-w-0 break-words text-text-primary">
            {forum.gameId ? (card?.title ?? <span className="text-text-secondary">{t("game.searching")}</span>) : t("topicForm.generalForum")}
          </dd>
        </div>
      </dl>
    </div>
  );
}

/**
 * Konu formu (giriş yapmış kullanıcı için). Doğrulama: başlık `validateTitle` (en çok `LIMITS.title`, tek satır), gövde
 * `validateText(LIMITS.postBody)`; hatalar ilk gönderim denemesinden sonra gösterilir (`touched`). Gönderim sırasında alanlar
 * kilitlenir; yayın `usePostPublish` ile yapılır (önce konu, sonra görseller). Görsel yükleme kısmen başarısız olursa konu
 * zaten oluşmuş olduğundan alanlar kilitli kalır ve yalnız eksik görseller yeniden denenir. Sağdaki önizleme yayındaki
 * gönderiyle aynı `PostContent` bileşenidir.
 */
function TopicForm({ accountId, forum }: { accountId: string; forum: Forum }) {
  const t = useTranslations("Community");
  const id = useId();

  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [images, setImages] = useState<LocalImage[]>([]);
  const [activeKey, setActiveKey] = useState<string | null>(null);
  const [touched, setTouched] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  // Önizleme zamanı bir kez sabitlenir (render sırasında saat okunmaz, her render'da değişmez).
  const [now] = useState(() => new Date().toISOString());

  const author = useAuthors([accountId], true);
  const game = useGames([forum.gameId]);

  const titleIssue = validateTitle(title);
  const bodyIssue = validateText(body, LIMITS.postBody);
  const invalid = titleIssue !== null || bodyIssue !== null;

  const forumHref = { pathname: "/community/forums/[forumId]" as const, params: { forumId: forum.id } };
  const { publish, created, locked, done, start } = usePostPublish({
    images,
    setImages,
    create: () => createPost({ forumId: forum.id, title: title.trim(), body: body.trim() }),
    destination: forumHref,
    kind: "topic"
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    if (publish.pending) return;
    setTouched(true);
    if (invalid && !locked) return;
    // Konu zaten oluştuysa (yalnız görseller yeniden deneniyor) tekrar onay istenmez.
    if (locked) void start();
    else setConfirmOpen(true);
  }

  const busy = publish.pending;
  const showTitleIssue = touched && titleIssue !== null;
  const titleLength = title.trim().length;
  const activeIndex = Math.max(0, images.findIndex((image) => image.key === activeKey));
  const mediaItems: MediaItem[] = images.map((image, index) => ({
    key: image.key,
    src: image.url,
    alt: t("images.previewAlt", { number: index + 1, name: image.file.name }),
    width: image.width,
    height: image.height
  }));
  const submitLabel = busy ? t("topicForm.publishing") : locked ? t("form.retryImages") : publish.error ? t("form.retry") : t("topicForm.submit");

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,25rem)]">
      <form
        onSubmit={submit}
        noValidate
        aria-busy={busy}
        aria-describedby={locked ? `${id}-created` : undefined}
        className="relative overflow-hidden rounded-panel border border-border bg-surface"
      >
        <div aria-hidden="true" className="h-1 bg-linear-to-r from-primary via-secondary to-transparent" />
        <fieldset disabled={busy} className="m-0 min-w-0 space-y-8 border-0 p-4 sm:p-6">
          <legend className="sr-only">{t("topicForm.title")}</legend>

          <ForumContext forum={forum} />

          <FormSection title={t("topicForm.sectionTitle")}>
            <div>
              <label htmlFor={`${id}-title`} className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("topicForm.titleLabel")} <span aria-hidden="true" className="text-brand-text">*</span>
              </label>
              <input
                id={`${id}-title`}
                value={title}
                maxLength={LIMITS.title}
                disabled={locked}
                onChange={(event) => setTitle(event.target.value)}
                aria-required="true"
                aria-invalid={showTitleIssue ? true : undefined}
                aria-describedby={`${id}-title-count${showTitleIssue ? ` ${id}-title-error` : ""}`}
                placeholder={t("topicForm.titlePlaceholder")}
                autoComplete="off"
                className={cn(inputClass, "font-display text-base font-semibold")}
              />
              <p id={`${id}-title-count`} className="mt-2 text-right text-xs tabular-nums text-text-secondary">
                {titleLength}/{LIMITS.title}
              </p>
              {showTitleIssue ? <FieldError id={`${id}-title-error`}>{t(`form.error.${titleIssue}`, { max: LIMITS.title })}</FieldError> : null}
            </div>
          </FormSection>

          <FormSection title={t("form.sectionDescription")}>
            <BodyField
              id={`${id}-body`}
              value={body}
              onChange={setBody}
              disabled={locked}
              issue={touched ? bodyIssue : null}
              placeholder={t("topicForm.bodyPlaceholder")}
            />
          </FormSection>

          <FormSection title={t("form.sectionMedia")} hint={t("form.sectionMediaHint")}>
            <ImagePicker items={images} setItems={setImages} addDisabled={locked} activeKey={activeKey} onActivate={setActiveKey} />
          </FormSection>
        </fieldset>

        <div className="space-y-4 border-t border-border bg-surface-elevated/40 p-4 sm:px-6 max-lg:sticky max-lg:bottom-0 max-lg:z-10 max-lg:bg-surface">
          {locked && created && !done && !busy ? (
            <div id={`${id}-created`} role="alert" className="space-y-3 rounded-control border border-warning/60 bg-warning/10 p-4 text-sm text-text-primary">
              <p>{t("topicForm.partial", { count: created.pending.length })}</p>
              {created.uploadError ? <ActionError error={created.uploadError} /> : null}
              <Link
                href={{ pathname: "/community/posts/[postId]", params: { postId: created.postId } }}
                className="inline-flex min-h-11 items-center font-semibold text-brand-text underline-offset-2 hover:underline"
              >
                {t("topicForm.openTopic")}
              </Link>
            </div>
          ) : (
            <ActionError error={busy ? undefined : publish.error} />
          )}
          <div className="flex justify-end">
            <div className="inline-grid w-full grid-cols-2 gap-3 sm:w-auto">
              <Link
                href={forumHref}
                aria-disabled={busy}
                tabIndex={busy ? -1 : undefined}
                className={cn(buttonClass, actionButtonClass, "sm:min-w-40", busy && "pointer-events-none opacity-50")}
              >
                {t("form.cancel")}
              </Link>
              <button type="submit" className={cn(primaryButtonClass, actionButtonClass, "sm:min-w-44")} disabled={busy || done}>
                <CommunityIcon name="send" className="size-5" />
                {submitLabel}
              </button>
            </div>
          </div>
        </div>
      </form>

      {confirmOpen ? (
        <ConfirmDialog
          title={t("topicForm.confirmTitle")}
          description={t("topicForm.confirmBody")}
          confirmLabel={t("topicForm.submit")}
          cancelLabel={t("form.cancel")}
          onCancel={() => setConfirmOpen(false)}
          onConfirm={() => {
            setConfirmOpen(false);
            void start();
          }}
        />
      ) : null}

      <aside aria-label={t("form.previewLabel")} className="lg:sticky lg:top-24 lg:self-start">
        <div className="mb-3 flex items-center gap-2.5">
          <span aria-hidden="true" className="h-4 w-1 bg-primary" />
          <h2 className="font-display text-base font-semibold text-text-primary">{t("form.preview")}</h2>
        </div>
        <p className="mb-3 text-sm leading-5 text-text-secondary">{t("topicForm.previewHelp")}</p>
        <article aria-label={t("form.previewLabel")} className={cn(panel, "p-4 sm:p-5")}>
          <PostContent
            headingId={`${id}-preview-heading`}
            lookups={{ author, game: (gid) => (gid ? (game(gid) ?? null) : null) }}
            authorId={accountId}
            createdAt={now}
            gameId={forum.gameId}
            contentType={null}
            category="GENERAL"
            title={title.trim() || null}
            body={body.trim() || null}
            media={
              mediaItems.length > 0 ? (
                <div className="mt-3">
                  <MediaCarousel
                    items={mediaItems}
                    variant="preview"
                    label={t("images.galleryLabel", { count: mediaItems.length })}
                    index={activeIndex}
                    onIndexChange={(index) => setActiveKey(mediaItems[index]?.key ?? null)}
                  />
                </div>
              ) : null
            }
          />
          {!title.trim() && !body.trim() ? <p className="mt-3 text-sm text-text-secondary">{t("topicForm.previewEmpty")}</p> : null}
        </article>
      </aside>
    </div>
  );
}
