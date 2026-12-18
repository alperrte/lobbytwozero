"use client";

import { useId, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { useAction } from "../hooks/use-action";
import { useGames } from "../hooks/use-directory";
import { useViewer } from "../hooks/use-viewer";
import { createForum } from "../services/community-api";
import { statusOf } from "../services/community-errors";
import { LIMITS, validateText } from "../schemas/community.schema";
import { CommunityFrame } from "./community-frame";
import { ActionError, buttonClass, FieldError, inputClass, primaryButtonClass } from "./community-ui";
import { ForumsPanel } from "./forums-panel";
import { GamePicker } from "./game-picker";

/**
 * Oyun forumları dizini (eski `/community/forums` adresi çalışmaya devam eder). Akışın sağındaki "Oyun Forumları" paneliyle
 * aynı içerik tam sayfada: forum/oyun adıyla arama, takip ettiğim forumlar ve keşfedilecek diğer forumlar. Forum oluşturma
 * yalnız ortak yönetim panelindedir (Community → Forumlar).
 */
export function ForumsScreen() {
  const t = useTranslations("Community");
  const viewer = useViewer();
  return (
    <CommunityFrame title={t("forums.title")} description={t("forums.description")}>
      <div className="max-w-2xl">
        <ForumsPanel viewer={viewer} />
      </div>
    </CommunityFrame>
  );
}

/**
 * Forum oluşturma (moderatör/yönetici; admin panelinde de kullanılır). Sıra: oyun (zorunlu, adı ve kapağıyla gösterilir),
 * başlık, açıklama (isteğe bağlı). Oyun seçilince başlık "[Oyun Adı] Forumu" olarak dolar; yönetici başlığı değiştirirse
 * sonraki oyun seçimleri onun yazdığını ezmez. Adres kısaltması (slug) gönderilmez: sunucu başlıktan benzersiz üretir. Her
 * oyunun tek forumu olabilir; sunucu ikincisini 409 ile reddeder.
 */
export function ForumForm({ onCancel, onCreated }: { onCancel: () => void; onCreated: () => void }) {
  const t = useTranslations("Community");
  const id = useId();
  const [gameId, setGameId] = useState("");
  const [titleInput, setTitleInput] = useState<string | null>(null);
  const [description, setDescription] = useState("");
  const [touched, setTouched] = useState(false);
  const game = useGames([gameId || null]);
  const gameTitle = gameId ? (game(gameId)?.title ?? null) : null;
  // Yönetici başlığa dokunmadıkça başlık seçilen oyundan türetilir.
  const title = titleInput ?? (gameTitle ? t("forums.titleFromGame", { game: gameTitle }) : "");
  const create = useAction(() =>
    createForum({ gameId, title: title.trim(), ...(description.trim() ? { description: description.trim() } : {}) })
  );

  const gameIssue = gameId ? null : "required";
  const titleIssue = validateText(title, LIMITS.forumTitle, { multiline: false });
  const descriptionIssue = validateText(description, LIMITS.forumDescription, { required: false });
  const taken = statusOf(create.error) === 409;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (gameIssue || titleIssue || descriptionIssue) return;
    const result = await create.run();
    if (result.ok) onCreated();
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-5">
      <div>
        <GamePicker
          id={`${id}-game`}
          label={t("forums.fieldGame")}
          value={gameId}
          onChange={(next) => {
            setGameId(next);
            create.clearError();
          }}
          describedBy={`${id}-game-hint${touched && gameIssue ? ` ${id}-game-error` : ""}`}
        />
        <p id={`${id}-game-hint`} className="mt-1.5 text-xs text-text-secondary">{t("forums.gameHint")}</p>
        {touched && gameIssue ? <FieldError id={`${id}-game-error`}>{t("forums.gameRequired")}</FieldError> : null}
      </div>
      <div>
        <label htmlFor={`${id}-title`} className="mb-1.5 block text-sm font-medium text-text-primary">
          {t("forums.fieldTitle")}
        </label>
        <input
          id={`${id}-title`}
          value={title}
          maxLength={LIMITS.forumTitle}
          onChange={(event) => setTitleInput(event.target.value)}
          aria-invalid={touched && titleIssue ? true : undefined}
          aria-describedby={`${id}-title-hint${touched && titleIssue ? ` ${id}-title-error` : ""}`}
          autoComplete="off"
          className={inputClass}
        />
        <p id={`${id}-title-hint`} className="mt-1.5 text-xs text-text-secondary">{t("forums.titleHint")}</p>
        {touched && titleIssue ? <FieldError id={`${id}-title-error`}>{t(`form.error.${titleIssue}`, { max: LIMITS.forumTitle })}</FieldError> : null}
      </div>
      <div>
        <label htmlFor={`${id}-description`} className="mb-1.5 block text-sm font-medium text-text-primary">
          {t("forums.fieldDescription")} <span className="font-normal text-text-secondary">({t("form.optional")})</span>
        </label>
        <textarea
          id={`${id}-description`}
          rows={3}
          value={description}
          onChange={(event) => setDescription(event.target.value)}
          aria-invalid={descriptionIssue ? true : undefined}
          aria-describedby={descriptionIssue ? `${id}-description-error` : undefined}
          className={`${inputClass} resize-y`}
        />
        {descriptionIssue ? <FieldError id={`${id}-description-error`}>{t(`form.error.${descriptionIssue}`, { max: LIMITS.forumDescription })}</FieldError> : null}
      </div>
      {taken ? (
        <p role="alert" className="rounded-control border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary">
          {t("forums.gameTaken")}
        </p>
      ) : (
        <ActionError error={create.error} />
      )}
      <div className="flex flex-wrap justify-end gap-3">
        <button type="button" className={buttonClass} onClick={onCancel} disabled={create.pending}>
          {t("state.cancel")}
        </button>
        <button type="submit" className={primaryButtonClass} disabled={create.pending || taken}>
          {create.pending ? t("state.working") : t("forums.createSubmit")}
        </button>
      </div>
    </form>
  );
}
