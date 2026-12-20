"use client";

import { useEffect, useId, useState, type FormEvent, type ReactNode } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAuthors, useGames } from "../hooks/use-directory";
import { usePostPublish } from "../hooks/use-post-publish";
import { createPost } from "../services/community-api";
import { isUuid } from "../services/post-query";
import { easterEggBody, easterEggSource } from "../services/easter-egg-source";
import { LIMITS, validateText, validateTitle, type FieldError as FieldIssue } from "../schemas/community.schema";
import { gameContentTypes, type GameContentType } from "../types/community.types";
import { CommunityFrame } from "./community-frame";
import { CommunityIcon } from "./community-icons";
import { ActionError, buttonClass, FieldError, inputClass, LoadingBlock, panel, primaryButtonClass } from "./community-ui";
import { GamePicker } from "./game-picker";
import { ImagePicker, type LocalImage } from "./image-picker";
import { MediaCarousel, type MediaItem } from "./media-carousel";
import { PostContent } from "./post-content";

/** Gövde sayacı yüzdesinin üst sınırı. */
const FULL_PERCENT = 100;
/** Bu doluluk yüzdesinden sonra sayaç "limite yakın" olarak vurgulanır. */
const NEAR_LIMIT_PERCENT = 90;

/** Form türü: serbest gönderi, oyuna bağlı gönderi ya da bir oyun içerik türü (rehber, yumurta, deneyim). */
type Mode = "post" | "game" | GameContentType;

/**
 * Gönderi oluşturma (topluluk akışı). Yayın akışı `usePostPublish`tadır: önce gönderi, sonra görseller sırayla; kısmi
 * görsel hatasında yalnız eksikler yeniden denenir. Form sırası: tür, oyun bağlantısı, görseller, açıklama. "Paylaş"
 * doğrulama geçince ortak onay modalını açar; istek yalnız onaydan sonra gider (vazgeçilirse form korunur). Forum konusu bu
 * ekranda açılmaz: eski `?forum=<id>` bağlantıları ayrı konu ekranına (`/community/forums/[forumId]/new`) yönlendirilir.
 */
export function PostFormScreen() {
  const t = useTranslations("Community");
  const session = useRequireSession();
  const router = useRouter();
  const params = useSearchParams();
  const forumParam = params.get("forum");
  const legacyForumId = forumParam && isUuid(forumParam) ? forumParam : null;

  useEffect(() => {
    if (legacyForumId) router.replace({ pathname: "/community/forums/[forumId]/new", params: { forumId: legacyForumId } });
  }, [legacyForumId, router]);

  return (
    <CommunityFrame title={t("form.titlePost")} description={t("form.description")} hideNav>
      {legacyForumId || session.status !== "authenticated" ? (
        <LoadingBlock rows={2} />
      ) : (
        <PostForm accountId={session.me.accountId} />
      )}
    </CommunityFrame>
  );
}

/** Bölüm başlığı: sol çizgi, tüm LTZ ekranlarındaki başlık işaretiyle aynıdır (konu ekranı da kullanır). */
export function FormSection({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <section className="space-y-3">
      <div>
        <div className="flex items-center gap-2.5">
          <span aria-hidden="true" className="h-4 w-1 bg-primary" />
          <h2 className="font-display text-base font-semibold text-text-primary">{title}</h2>
        </div>
        {hint ? <p className="mt-1 ps-3.5 text-sm leading-5 text-text-secondary">{hint}</p> : null}
      </div>
      {children}
    </section>
  );
}

/** Seçenek kartı: tamamı kırmızıya boyanmaz; yalnız seçili türün ikonu ve çerçevesi kırmızı vurgulanır. */
const choiceClass =
  "flex cursor-pointer items-center gap-3 rounded-control border border-control-border bg-background/60 p-3 transition-colors hover:border-text-secondary has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-focus has-[:disabled]:cursor-not-allowed has-[:disabled]:opacity-60";
const choiceIconClass =
  "flex size-10 shrink-0 items-center justify-center rounded-control border border-control-border text-text-secondary transition-colors peer-checked:border-primary peer-checked:text-brand-text";
/** "Vazgeç" ve "Paylaş" aynı genişlik/yükseklikte (ikisi de bu sınıfla, iki eşit sütunlu ızgarada). */
export const actionButtonClass = "h-12 min-h-12 w-full justify-center px-6 text-base";

/**
 * Gönderi formunun gövdesi (giriş yapmış kullanıcı için). Tür `mode` ile seçilir; oyun içerik türünde oyun ve başlık zorunludur.
 * Doğrulama `validateText(LIMITS.postBody)`, `validateTitle` ve (yumurtada) kaynak adresi ile yapılır; hatalar gönderim denemesinden
 * sonra gösterilir (`touched`). Sağdaki önizleme yayındaki gönderiyle aynı `PostContent` bileşenidir.
 */
function PostForm({ accountId }: { accountId: string }) {
  const t = useTranslations("Community");
  const id = useId();

  const [mode, setMode] = useState<Mode>("post");
  const [body, setBody] = useState("");
  const [heading, setHeading] = useState("");
  const [source, setSource] = useState("");
  const [gameId, setGameId] = useState("");
  const [images, setImages] = useState<LocalImage[]>([]);
  const [activeKey, setActiveKey] = useState<string | null>(null);
  const [touched, setTouched] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  // Önizleme zamanı bir kez sabitlenir (render sırasında saat okunmaz, her render'da değişmez).
  const [now] = useState(() => new Date().toISOString());

  const author = useAuthors([accountId], true);
  const game = useGames([gameId || null]);

  // "Oyun içeriği" ya da bir içerik türü (GAME-11) seçilince oyun bağlantısı zorunludur. İçerik türünde başlık zorunludur;
  // kaynak bağlantısı Easter Egg'de zorunlu, diğer türlerde isteğe bağlıdır ve gövdenin son satırı olarak gönderilir.
  const contentType = mode !== "post" && mode !== "game" ? mode : null;
  const gameRequired = mode !== "post";
  const link = contentType ? easterEggSource(source) : null;
  const invalidSource = !!contentType && (contentType === "EASTER_EGGS" || !!source.trim()) && !link;
  const payloadBody = link ? easterEggBody(body, link) : body.trim();
  const bodyIssue = validateText(body, LIMITS.postBody) ?? validateText(payloadBody, LIMITS.postBody);
  const titleIssue = contentType ? validateTitle(heading) : null;
  const gameIssue: FieldIssue | null = gameRequired && !gameId ? "required" : null;
  const invalid = bodyIssue !== null || gameIssue !== null || titleIssue !== null || invalidSource;

  const { publish, created, locked, done, start } = usePostPublish({
    images,
    setImages,
    create: () =>
      createPost({
        body: payloadBody,
        ...(contentType ? { contentType, title: heading.trim() } : {}),
        ...(gameId ? { gameId } : {})
      }),
    destination: "/community"
  });

  /** Form gönderimi: doğrulama geçerse onay modalı açılır; paylaşım isteği yalnız onaydan sonra gönderilir. */
  function submit(event: FormEvent) {
    event.preventDefault();
    if (publish.pending) return;
    setTouched(true);
    if (invalid && !locked) return;
    // Gönderi zaten oluşmuşsa (yalnız görseller yeniden deneniyor) tekrar onay istenmez.
    if (locked) void start();
    else setConfirmOpen(true);
  }

  const showError = (issue: FieldIssue | null) => touched && issue !== null;
  const activeIndex = Math.max(0, images.findIndex((image) => image.key === activeKey));
  const mediaItems: MediaItem[] = images.map((image, index) => ({
    key: image.key,
    src: image.url,
    alt: t("images.previewAlt", { number: index + 1, name: image.file.name }),
    width: image.width,
    height: image.height
  }));
  const gameTitle = gameId ? (game(gameId)?.title ?? null) : null;
  const busy = publish.pending;
  const submitLabel = busy ? t("form.publishing") : locked ? t("form.retryImages") : publish.error ? t("form.retry") : t("form.submit");

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,25rem)]">
      <form
        onSubmit={submit}
        noValidate
        aria-busy={busy}
        aria-describedby={locked ? `${id}-created` : undefined}
        className="relative overflow-hidden rounded-panel border border-border bg-surface"
      >
        <div aria-hidden="true" className="h-1 bg-gradient-to-r from-primary via-secondary to-transparent" />
        <fieldset disabled={busy} className="m-0 min-w-0 space-y-8 border-0 p-4 sm:p-6">
          <legend className="sr-only">{t("form.titlePost")}</legend>

          <FormSection title={t("form.sectionKind")} hint={t("form.sectionKindHint")}>
              <fieldset disabled={locked} className="m-0 min-w-0 border-0 p-0">
                <legend className="sr-only">{t("form.type")}</legend>
                <div className="grid gap-3 sm:grid-cols-2">
                  <label className={choiceClass}>
                    <input type="radio" name={`${id}-mode`} className="peer sr-only" checked={mode === "post"} onChange={() => setMode("post")} />
                    <span aria-hidden="true" className={choiceIconClass}>
                      <Icon name="messages" className="size-5" />
                    </span>
                    <span className="block font-display text-sm font-semibold text-text-primary">{t("form.modePost")}</span>
                  </label>
                  <label className={choiceClass}>
                    <input type="radio" name={`${id}-mode`} className="peer sr-only" checked={mode === "game"} onChange={() => setMode("game")} />
                    <span aria-hidden="true" className={choiceIconClass}>
                      <Icon name="gamepad" className="size-5" />
                    </span>
                    <span className="block font-display text-sm font-semibold text-text-primary">{t("form.modeGame")}</span>
                  </label>
                  {gameContentTypes.map(type => (
                    <label className={choiceClass} key={type}>
                      <input type="radio" name={`${id}-mode`} className="peer sr-only" checked={mode === type} onChange={() => setMode(type)} />
                      <span className="block font-display text-sm font-semibold">{t(`post.contentType.${type}`)}</span>
                    </label>
                  ))}
                </div>

              </fieldset>
            </FormSection>

            <FormSection title={t("form.sectionGame")} hint={gameRequired ? t("form.sectionGameRequiredHint") : t("form.sectionGameHint")}>
              <GamePicker
                id={`${id}-game`}
                label={gameRequired ? t("form.gameRequired") : t("form.gameOptional")}
                value={gameId}
                onChange={setGameId}
                disabled={locked}
                describedBy={showError(gameIssue) ? `${id}-game-error` : undefined}
              />
              {showError(gameIssue) ? <FieldError id={`${id}-game-error`}>{t("form.error.gameRequired")}</FieldError> : null}
            </FormSection>

          {contentType && <FormSection title={t(`post.contentType.${contentType}`)}>
            <label className="grid gap-1">{t("form.titleLabel")}
              <input className={inputClass} value={heading} maxLength={LIMITS.title} disabled={locked}
                aria-invalid={touched && !!titleIssue} onChange={event => setHeading(event.target.value)} />
            </label>
            {touched && titleIssue && <FieldError id={`${id}-easter-title`}>{t(`form.error.${titleIssue}`, { max: LIMITS.title })}</FieldError>}
            <label className="grid gap-1">{t("post.source")}
              <input type="url" className={inputClass} value={source} maxLength={500} disabled={locked}
                aria-invalid={touched && invalidSource} onChange={event => setSource(event.target.value)} />
            </label>
            {touched && invalidSource && <FieldError id={`${id}-easter-source`}>{t("form.easterSourceInvalid")}</FieldError>}
          </FormSection>}

          <FormSection title={t("form.sectionMedia")} hint={t("form.sectionMediaHint")}>
            <ImagePicker
              items={images}
              setItems={setImages}
              addDisabled={locked}
              activeKey={activeKey}
              onActivate={setActiveKey}
            />
          </FormSection>

          <FormSection title={t("form.sectionDescription")}>
            <BodyField
              id={`${id}-body`}
              value={body}
              onChange={setBody}
              disabled={locked}
              issue={showError(bodyIssue) ? bodyIssue : null}
              placeholder={t("form.bodyPlaceholder")}
            />
          </FormSection>

        </fieldset>

        <div className="space-y-4 border-t border-border bg-surface-elevated/40 p-4 sm:px-6 max-lg:sticky max-lg:bottom-0 max-lg:z-10 max-lg:bg-surface">
          {locked && created && !done && !busy ? (
            <div id={`${id}-created`} role="alert" className="space-y-3 rounded-control border border-warning/60 bg-warning/10 p-4 text-sm text-text-primary">
              <p>{t("form.partial", { count: created.pending.length })}</p>
              {created.uploadError ? <ActionError error={created.uploadError} /> : null}
              <Link
                href={{ pathname: "/community/posts/[postId]", params: { postId: created.postId } }}
                className="inline-flex min-h-11 items-center font-semibold text-brand-text underline-offset-2 hover:underline"
              >
                {t("form.openPost")}
              </Link>
            </div>
          ) : (
            <ActionError error={busy ? undefined : publish.error} />
          )}
          <div className="flex justify-end">
            <div className="inline-grid w-full grid-cols-2 gap-3 sm:w-auto">
              <Link
                href="/community"
                aria-disabled={busy}
                tabIndex={busy ? -1 : undefined}
                className={cn(buttonClass, actionButtonClass, "sm:min-w-40", busy && "pointer-events-none opacity-50")}
              >
                {t("form.cancel")}
              </Link>
              <button type="submit" className={cn(primaryButtonClass, actionButtonClass, "sm:min-w-40")} disabled={busy || done}>
                <CommunityIcon name="send" className="size-5" />
                {submitLabel}
              </button>
            </div>
          </div>
        </div>
      </form>

      {confirmOpen ? (
        <ConfirmDialog
          title={t("form.confirmTitle")}
          description={t("form.confirmBody")}
          confirmLabel={t("form.submit")}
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
        <p className="mb-3 text-sm leading-5 text-text-secondary">{t("form.previewHelp")}</p>
        <article aria-label={t("form.previewLabel")} className={cn(panel, "p-4 sm:p-5")}>
          <PostContent
            headingId={`${id}-preview-heading`}
            lookups={{ author, game: (gid) => (gid ? (game(gid) ?? null) : null) }}
            authorId={accountId}
            createdAt={now}
            gameId={gameId || null}
            contentType={contentType}
            category="GENERAL"
            title={contentType ? heading.trim() || null : null}
            body={payloadBody || null}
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
          {!body.trim() ? <p className="mt-3 text-sm text-text-secondary">{t("form.previewEmpty")}</p> : null}
          {gameId && !gameTitle ? <p className="sr-only">{t("game.selected")}</p> : null}
        </article>
      </aside>
    </div>
  );
}

/**
 * Açıklama (gövde) alanı: düz metin, en çok `LIMITS.postBody` karakter, doluluk çubuğu ve sayaç. Gönderi ve forum konusu
 * formları aynı alanı ve aynı doğrulamayı kullanır; `issue` yalnız gösterilecek hata (dokunulmadıysa null).
 */
/**
 * Gövde (açıklama) alanı: karakter sayacı, doluluk yüzdesi ve doğrulama hatası. Yüzde `NEAR_LIMIT_PERCENT` ve üstünde sayaç
 * "limite yakın" olarak vurgulanır. Gönderi ve konu formları ortak kullanır.
 */
export function BodyField({
  id,
  value,
  onChange,
  disabled,
  issue,
  placeholder,
  label
}: {
  id: string;
  value: string;
  onChange: (value: string) => void;
  disabled: boolean;
  issue: FieldIssue | null;
  placeholder: string;
  label?: string;
}) {
  const t = useTranslations("Community");
  const length = value.trim().length;
  const percent = Math.min(FULL_PERCENT, Math.round((length / LIMITS.postBody) * FULL_PERCENT));
  const nearLimit = percent >= NEAR_LIMIT_PERCENT;
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-text-primary">
        {label ?? t("form.bodyLabel")} <span aria-hidden="true" className="text-brand-text">*</span>
      </label>
      <textarea
        id={id}
        rows={8}
        maxLength={LIMITS.postBody}
        value={value}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
        aria-required="true"
        aria-invalid={issue ? true : undefined}
        aria-describedby={`${id}-count${issue ? ` ${id}-error` : ""}`}
        placeholder={placeholder}
        className={cn(inputClass, "min-h-44 resize-y text-[0.9375rem] leading-7")}
      />
      <div id={`${id}-count`} className="mt-2 flex items-center gap-3 text-xs text-text-secondary">
        <span className="min-w-0 flex-1">{t("form.plainText")}</span>
        <span aria-hidden="true" className="h-1 w-20 shrink-0 overflow-hidden bg-border">
          <span className={cn("block h-full", nearLimit ? "bg-warning" : "bg-primary")} style={{ width: `${percent}%` }} />
        </span>
        <span className={cn("tabular-nums", nearLimit && "font-semibold text-text-primary")}>
          {length}/{LIMITS.postBody}
        </span>
      </div>
      {issue ? <FieldError id={`${id}-error`}>{t(`form.error.${issue}`, { max: LIMITS.postBody })}</FieldError> : null}
    </div>
  );
}
