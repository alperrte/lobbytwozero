"use client";

import { useId, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { Select } from "@/shared/components/ui/select";
import { Icon } from "@/shared/components/ui/icons";
import { useAction } from "../hooks/use-action";
import {
  deletePostImage,
  fetchPost,
  linkPostGame,
  unlinkPostGame,
  updatePost,
  uploadPostImage
} from "../services/community-api";
import { easterEggBody, easterEggSource, splitEasterEggBody } from "../services/easter-egg-source";
import { LIMITS, validateText, validateTitle } from "../schemas/community.schema";
import { postCategories, type PostCategory, type PostImage, type PostView } from "../types/community.types";
import { actionClass, ActionError, buttonClass, FieldError, inputClass, panel, primaryButtonClass } from "./community-ui";
import { GamePicker } from "./game-picker";
import { ImagePicker, releaseLocalImage, type LocalImage } from "./image-picker";
import { PostImageView } from "./post-parts";

/**
 * Gönderi düzenleme (yalnız sahip; yetkiyi sunucu denetler). Metin/kategori/başlık `PATCH`, oyun bağlantısı `PUT/DELETE
 * /game`, görseller ayrı uçlardır. Başlık türlü içerikte ve forum konusunda düzenlenir (başlıksız eski konu boş bırakılabilir,
 * var olan başlık silinemez); oyun bağlantısı forum konusunda düzenlenemez.
 * Adımlar sırayla çalışır ve idempotenttir: kısmen başarısız kayıtta yeniden denemek güvenlidir.
 *
 * Doğrulama: gövde `LIMITS.postBody` (kaynak bağlantısı eklenmiş hâliyle de), başlık `validateTitle`, `EASTER_EGGS` türünde geçerli
 * https kaynak adresi; türlü içerikte oyun zorunludur. Hatalar ilk kaydetme denemesinden sonra gösterilir (`touched`). Yeni
 * görseller kayıttan sonra sırayla yüklenir; eksik kalanlar listede kalır ve yeniden denenir. Kayıt bitince güncel gönderi sunucudan
 * okunur (yerel tahmin yazılmaz).
 */
export function PostEditor({ post, onDone, onCancel }: { post: PostView; onDone: (post: PostView) => void; onCancel: () => void }) {
  const t = useTranslations("Community");
  const id = useId();
  const [heading, setHeading] = useState(post.title ?? "");
  const easterEgg = post.contentType === "EASTER_EGGS";
  const original = easterEgg ? splitEasterEggBody(post.body ?? "") : { description: post.body ?? "", source: null };
  const [body, setBody] = useState(original.description);
  const [source, setSource] = useState(original.source ?? "");
  const [category, setCategory] = useState<PostCategory>(post.category);
  const [gameId, setGameId] = useState(post.gameId ?? "");
  const [existing, setExisting] = useState<PostImage[]>(post.images);
  const [added, setAdded] = useState<LocalImage[]>([]);
  const [touched, setTouched] = useState(false);

  // `typed` oyun içerik türlü gönderi (rehber/yumurta/deneyim); `inForum` forum konusu. İkisinde de başlık düzenlenir.
  const typed = post.contentType !== null;
  const inForum = post.forumId !== null;
  // Başlıksız (V186 öncesi) konu boş kalabilir; başlığı olan konu ve türlü içerik boş başlıkla kaydedilemez.
  const titled = typed || inForum;
  const titleOptional = inForum && !typed && post.title === null && heading.trim() === "";
  const titleIssue = titled && !titleOptional ? validateTitle(heading) : null;
  const sourceLink = easterEgg && source.trim() ? easterEggSource(source.trim()) : null;
  const sourceInvalid = easterEgg && !!source.trim() && !sourceLink;
  const payloadBody = sourceLink ? easterEggBody(body, sourceLink) : body.trim();
  const bodyIssue = validateText(body, LIMITS.postBody) ?? validateText(payloadBody, LIMITS.postBody);
  const gameIssue = typed && !gameId ? "required" : null;
  const invalid = sourceInvalid || titleIssue !== null || bodyIssue !== null || gameIssue !== null;

  const removeImage = useAction(async (image: PostImage) => {
    await deletePostImage(post.id, image.id);
    setExisting((current) => current.filter((item) => item.id !== image.id));
  });

  const save = useAction(async () => {
    await updatePost(post.id, {
      body: payloadBody,
      ...(titled && !titleOptional ? { title: heading.trim() } : {}),
      ...(!typed && !inForum && category !== post.category ? { category } : {})
    });
    if (!inForum && gameId !== (post.gameId ?? "")) {
      if (gameId) await linkPostGame(post.id, gameId);
      else await unlinkPostGame(post.id);
    }
    const failed: LocalImage[] = [];
    let uploadError: unknown;
    for (const image of added) {
      try {
        await uploadPostImage(post.id, image.file);
        releaseLocalImage(image);
      } catch (error) {
        failed.push(image);
        uploadError = error;
      }
    }
    setAdded(failed);
    // Güncel durum sunucudan okunur (sayaçlar ve görsel listesi dahil); yerel tahmin yazılmaz.
    const fresh = await fetchPost(post.id);
    return { fresh, failed: failed.length, uploadError };
  });

  async function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (invalid) return;
    const result = await save.run();
    if (result.ok && result.value.failed === 0) onDone(result.value.fresh);
    else if (result.ok) setExisting(result.value.fresh.images);
  }

  const busy = save.pending || removeImage.pending;

  return (
    <form onSubmit={submit} noValidate className={`${panel} space-y-5 p-4 sm:p-6`}>
      <h2 className="font-display text-xl font-semibold text-text-primary">{t("edit.title")}</h2>

      {easterEgg && <div>
        <label className="grid gap-1">{t("post.source")}
          <input type="url" value={source} className={inputClass} maxLength={500} disabled={busy}
            aria-invalid={touched && sourceInvalid} onChange={event => setSource(event.target.value)} />
        </label>
        {touched && sourceInvalid && <FieldError id={`${id}-source-error`}>{t("form.easterSourceInvalid")}</FieldError>}
      </div>}

      {titled ? (
        <div>
          <label htmlFor={`${id}-title`} className="mb-1.5 block text-sm font-medium text-text-primary">
            {t("form.titleLabel")}
          </label>
          <input id={`${id}-title`} value={heading} onChange={(event) => setHeading(event.target.value)} maxLength={LIMITS.title} aria-invalid={touched && titleIssue ? true : undefined} aria-describedby={touched && titleIssue ? `${id}-title-error` : undefined} className={inputClass} />
          {touched && titleIssue ? <FieldError id={`${id}-title-error`}>{t(`form.error.${titleIssue}`, { max: LIMITS.title })}</FieldError> : null}
        </div>
      ) : null}

      <div>
        <label htmlFor={`${id}-body`} className="mb-1.5 block text-sm font-medium text-text-primary">
          {t("form.bodyLabel")}
        </label>
        <textarea id={`${id}-body`} rows={7} value={body} maxLength={LIMITS.postBody} onChange={(event) => setBody(event.target.value)} aria-invalid={touched && bodyIssue ? true : undefined} aria-describedby={touched && bodyIssue ? `${id}-body-error` : undefined} className={`${inputClass} resize-y leading-6`} />
        <p className="mt-1 text-xs tabular-nums text-text-secondary">{body.trim().length}/{LIMITS.postBody}</p>
        {touched && bodyIssue ? <FieldError id={`${id}-body-error`}>{t(`form.error.${bodyIssue}`, { max: LIMITS.postBody })}</FieldError> : null}
      </div>

      {!inForum || !typed ? (
        <div className="grid gap-4 sm:grid-cols-2">
          {!inForum ? (
            <div>
              <GamePicker id={`${id}-game`} label={typed ? t("form.gameRequired") : t("form.gameOptional")} value={gameId} onChange={setGameId} />
              {touched && gameIssue ? <FieldError id={`${id}-game-error`}>{t("form.error.gameRequired")}</FieldError> : null}
            </div>
          ) : null}
          {!typed && !inForum ? (
            <div>
              <label htmlFor={`${id}-category`} className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("form.category")}
              </label>
              <Select
                id={`${id}-category`}
                value={category}
                onChange={(value) => setCategory(value as PostCategory)}
                options={postCategories.map((value) => ({ value, label: t(`category.${value}`) }))}
              />
            </div>
          ) : null}
        </div>
      ) : null}

      <div>
        <p className="mb-2 text-sm font-medium text-text-primary">{t("form.images")}</p>
        {existing.length > 0 ? (
          <ul className="mb-3 grid grid-cols-[repeat(auto-fill,minmax(5.75rem,1fr))] gap-3">
            {existing.map((image, index) => (
              <li key={image.id} className="overflow-hidden rounded-control border border-border bg-surface-elevated">
                <PostImageView image={image} index={index} className="aspect-square max-h-none rounded-none border-0 object-cover" />
                <button type="button" className={`${actionClass} w-full justify-center border-t border-border text-xs`} disabled={busy} aria-label={t("edit.removeImage", { number: index + 1 })} onClick={() => void removeImage.run(image)}>
                  <Icon name="close" className="size-4" />
                  {index + 1}
                </button>
              </li>
            ))}
          </ul>
        ) : null}
        <ActionError error={removeImage.error} />
        <ImagePicker items={added} setItems={setAdded} remoteCount={existing.length} disabled={busy} activeKey={null} />
        {existing.length > 0 ? <p className="mt-2 text-xs leading-5 text-text-secondary">{t("edit.orderLocked")}</p> : null}
      </div>

      {save.error === undefined && added.length > 0 && !save.pending && touched ? (
        <p role="alert" className="rounded-control border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary">
          {t("edit.partial", { count: added.length })}
        </p>
      ) : null}
      <ActionError error={save.error} />

      <div className="flex flex-wrap justify-end gap-3 border-t border-border pt-4">
        <button type="button" className={buttonClass} onClick={onCancel} disabled={busy}>
          {t("form.cancel")}
        </button>
        <button type="submit" className={primaryButtonClass} disabled={busy}>
          {save.pending ? t("state.working") : t("edit.save")}
        </button>
      </div>
    </form>
  );
}
