"use client";

import { useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { HTTP_STATUS } from "@/shared/constants/http-status";
import { ApiHttpError } from "@/shared/lib/api/client";
import { CardSnake } from "@/shared/components/ui/card-snake";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { MAX_FAVORITES } from "../catalog/games";
import { useCatalogLabels } from "../hooks/use-catalog-labels";
import { useMyProfile } from "../hooks/use-my-profile";
import { removeMyImage, updateMyProfile, uploadMyImage } from "../services/profile-api";
import { emitProfileChanged } from "../services/profile-events";
import { BIO_MAX, DISPLAY_NAME_MAX, DISPLAY_NAME_MIN, type ImageKind, type MyProfile, type PlayerType } from "../types/profile.types";
import { CountrySelect } from "./country-select";
import { EDIT_SECTIONS, type EditSection } from "./edit-sections";
import { OptionPicker } from "./option-picker";
import { PlayerTypePicker } from "./player-type-picker";
import { ProfileAvatar } from "./profile-avatar";
import { ProfileHeader } from "./profile-header";
import { ProfileStateNotice } from "./profile-state-notice";
import { sectionSlug } from "./section-slugs";
import {
  BackLabel,
  backButtonClass,
  crumbLinkClass,
  SettingsBreadcrumb,
  SettingsCard,
  SettingsHeader,
  SettingsNav,
  useActiveSection,
  useHashTarget,
  type SettingsNavGroup
} from "./settings-layout";

/** Düzenleme bölümlerinin menü ve kart simgeleri. */
const SECTION_ICONS: Record<EditSection, IconName> = { images: "image", info: "user", prefs: "gamepad" };

/** Bir megabayttaki bayt sayısı. */
const BYTES_PER_MB = 1024 * 1024;

/** Görsel türü başına dosya boyutu üst sınırı; aşan dosya sunucuya gönderilmeden reddedilir. */
const MAX_BYTES: Record<ImageKind, number> = { avatar: 2 * BYTES_PER_MB, cover: 4 * BYTES_PER_MB };
/** Yüklenebilen görsel türleri; sunucunun kabul ettiği listeyle aynıdır. */
const IMAGE_TYPES = ["image/jpeg", "image/png", "image/gif"];

/** Ülke alanı: ISO 3166-1 alfa-2 biçiminde iki harfli kod (ör. `TR`). */
const COUNTRY_CODE = /^[A-Za-z]{2}$/;

const inputClass =
  "min-h-11 w-full rounded-control border border-control-border bg-surface px-3 text-text-primary placeholder:text-text-secondary";
const buttonClass =
  "inline-flex min-h-10 items-center justify-center rounded-control border border-control-border px-4 text-sm font-semibold transition-colors duration-150 hover:bg-surface-elevated aria-disabled:opacity-60";

/** Hata kodunu kullanıcı mesajı anahtarına çevirir; teknik ayrıntı gösterilmez. */
function errorKey(error: unknown): string {
  if (!(error instanceof ApiHttpError)) {
    return "generic";
  }
  if (error.status === 0) return "network";
  if (error.code === "IMAGE_REJECTED") return "imageRejected";
  if (error.code === "IMAGE_MODERATION_UNAVAILABLE") return "moderationUnavailable";
  if (error.code === "CONCURRENT_MODIFICATION") return "conflict";
  if (error.status === HTTP_STATUS.PAYLOAD_TOO_LARGE) return "tooLarge";
  if (error.status === HTTP_STATUS.UNSUPPORTED_MEDIA_TYPE) return "unsupported";
  if (error.status === HTTP_STATUS.TOO_MANY_REQUESTS) return "rateLimited";
  if (error.status === HTTP_STATUS.SERVICE_UNAVAILABLE) return "busy";
  if (error.code === "INVALID_DISPLAY_NAME") return "displayName";
  if (error.code === "DISPLAY_NAME_NOT_ALLOWED") return "displayNameNotAllowed";
  if (error.code === "BIO_NOT_ALLOWED") return "bioNotAllowed";
  if (error.code === "INVALID_IMAGE" || error.code === "INVALID_IMAGE_DIMENSIONS") return "invalidImage";
  if (error.status === HTTP_STATUS.BAD_REQUEST) return "invalid";
  return "generic";
}

/** Profil düzenleme: görseller, ad, biyografi, ülke, oyuncu tipi ve favori tür/platform etiketleri. */
export function ProfileEditForm() {
  const session = useRequireSession();
  const { state, retry } = useMyProfile(session.status === "authenticated");
  const t = useTranslations("Profile");

  if (session.status !== "authenticated" || state.status === "loading") {
    return (
      <p role="status" className="text-text-secondary">
        {t("loading")}
      </p>
    );
  }
  if (state.status === "error") {
    return (
      <ProfileStateNotice title={t("errorTitle")} body={t("errorBody")} actionLabel={t("retry")} onAction={retry} />
    );
  }
  return (
    <EditFields initial={state.profile} />
  );
}

/** Formda düzenlenen, henüz kaydedilmemiş profil alanları. */
type Draft = {
  displayName: string;
  bio: string;
  country: string;
  types: PlayerType[];
  genres: string[];
  platforms: string[];
};

/** Kaydetme onayında listelenen değişmiş alan adları. */
type ChangedField = "displayName" | "bio" | "country" | "playerTypes" | "genres" | "platforms";

/** Sunucudaki profilden formun başlangıç taslağını üretir (boş alanlar boş metin olur). */
function draftOf(profile: MyProfile): Draft {
  return {
    displayName: profile.displayName ?? "",
    bio: profile.bio ?? "",
    country: profile.country ?? "",
    types: profile.playerTypes,
    genres: profile.favoriteGenres,
    platforms: profile.favoritePlatforms
  };
}

/** İki listenin sıradan bağımsız aynı öğeleri içerip içermediği. */
const sameSet = (a: readonly string[], b: readonly string[]) => a.length === b.length && a.every((item) => b.includes(item));

/** Kayıtlı profille taslak arasındaki farklı alanlar (boşluklar ve ülke büyük/küçük harfi sunucu gibi normalleştirilir). */
export function changedFields(saved: Draft, draft: Draft): ChangedField[] {
  const changed: ChangedField[] = [];
  if (draft.displayName.trim() !== saved.displayName) changed.push("displayName");
  if (draft.bio.trim() !== saved.bio) changed.push("bio");
  if (draft.country.trim().toUpperCase() !== saved.country.toUpperCase()) changed.push("country");
  if (!sameSet(draft.types, saved.types)) changed.push("playerTypes");
  if (!sameSet(draft.genres, saved.genres)) changed.push("genres");
  if (!sameSet(draft.platforms, saved.platforms)) changed.push("platforms");
  return changed;
}

/** Açık onay penceresi: kaydet, vazgeç ya da yok. */
type Dialog = "save" | "discard" | null;

/**
 * Profil bilgileri formu: görünen ad, biyografi, ülke, oyuncu tipi, tür ve platform. Alanlar sunucu kurallarıyla
 * istemcide de doğrulanır; kaydetmeden önce değişen alanlar onaya sunulur.
 */
function EditFields({ initial }: { initial: MyProfile }) {
  const t = useTranslations("Profile");
  const te = useTranslations("Profile.errors");
  const labels = useCatalogLabels();
  const router = useRouter();
  const locale = useLocale();
  const ids = { name: useId(), nameError: useId(), bio: useId(), country: useId(), hint: useId() };
  const [profile, setProfile] = useState(initial);
  const [displayName, setDisplayName] = useState(initial.displayName ?? "");
  const [bio, setBio] = useState(initial.bio ?? "");
  const [country, setCountry] = useState(initial.country ?? "");
  const [types, setTypes] = useState<PlayerType[]>(initial.playerTypes);
  const [genres, setGenres] = useState(initial.favoriteGenres);
  const [platforms, setPlatforms] = useState(initial.favoritePlatforms);
  const [busy, setBusy] = useState(false);
  const [dialog, setDialog] = useState<Dialog>(null);
  const [message, setMessage] = useState<{ kind: "ok" | "error"; text: string } | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  // Ad hatası alanın altında gösterilir: sayfa sonundaki mesaj, kullanıcı ad alanındayken ekranda görünmez.
  const [nameError, setNameError] = useState<string | null>(null);
  const nameInput = useRef<HTMLInputElement>(null);
  const active = useActiveSection(EDIT_SECTIONS.map((section) => sectionSlug(section, locale)));
  useHashTarget(locale);

  const changed = changedFields(draftOf(profile), { displayName, bio, country, types, genres, platforms });
  const dirty = changed.length > 0;

  // Kaydedilmemiş değişiklikle sekme kapatılırken/yenilenirken tarayıcı uyarısı.
  useEffect(() => {
    if (!dirty) {
      return;
    }
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  // Onay penceresi kapanırken odağı geri verir; bu etki ondan sonra çalışır ve odağı hatalı ad alanına taşır.
  useEffect(() => {
    if (nameError) {
      nameInput.current?.focus();
    }
  }, [nameError]);

  /** Biçim hatası varsa bildirir ve onay penceresini hiç açmaz; yoksa onay penceresini açar. */
  function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (busy || !dirty) return;
    const name = displayName.trim();
    const length = Array.from(name).length;
    // Kayıtlı (eski kurallarla 32'ye kadar) ad değiştirilmeden gönderilebilir; yalnız yeni ad sınıra uymalı.
    const nameChanged = name !== (profile.displayName ?? "");
    if (nameChanged && name !== "" && (length < DISPLAY_NAME_MIN || length > DISPLAY_NAME_MAX)) {
      setNameError(te("displayName"));
      return;
    }
    setNameError(null);
    if (country.trim() !== "" && !COUNTRY_CODE.test(country.trim())) {
      setFieldError(t("errors.country"));
      return;
    }
    setFieldError(null);
    setDialog("save");
  }

  async function save() {
    if (busy) return;
    setBusy(true);
    setMessage(null);
    try {
      const saved = await updateMyProfile({
        version: profile.version,
        displayName: displayName.trim(),
        bio: bio.trim(),
        country: country.trim().toUpperCase(),
        playerTypes: types,
        favoriteGenres: genres,
        favoritePlatforms: platforms
      });
      setProfile(saved);
      emitProfileChanged();
      // Sunucu yanıtı kesinleşmeden "kaydedildi" denmez; alanlar sunucunun normalleştirdiği değere çekilir.
      setDisplayName(saved.displayName ?? "");
      setBio(saved.bio ?? "");
      setCountry(saved.country ?? "");
      setTypes(saved.playerTypes);
      setGenres(saved.favoriteGenres);
      setPlatforms(saved.favoritePlatforms);
      setMessage({ kind: "ok", text: t("saved") });
    } catch (error) {
      const key = errorKey(error);
      if (key === "displayName" || key === "displayNameNotAllowed") {
        setNameError(te(key));
      } else {
        setMessage({ kind: "error", text: te(key) });
      }
    } finally {
      setBusy(false);
      setDialog(null);
    }
  }

  /** Geri/Vazgeç: değişiklik yoksa doğrudan çıkar, varsa önce onay ister. */
  function leave() {
    if (dirty) {
      setDialog("discard");
    } else {
      router.push("/profile");
    }
  }

  const previewName = displayName.trim() === "" ? null : displayName.trim();
  const navGroups: SettingsNavGroup[] = [
    {
      id: "edit",
      items: EDIT_SECTIONS.map((section) => ({
        id: sectionSlug(section, locale),
        label: t(`sections.${section satisfies EditSection}`),
        icon: SECTION_ICONS[section]
      }))
    }
  ];

  return (
    <form onSubmit={onSubmit} noValidate className="ltz-rounded flex flex-col gap-6">
      <SettingsHeader
        breadcrumb={
          <SettingsBreadcrumb
            label={t("breadcrumb")}
            parent={
              // Bağlantı değil düğme: kaydedilmemiş değişiklik varsa çıkmadan önce onay sorulur.
              <button type="button" onClick={leave} className={crumbLinkClass}>
                {t("profileCrumb")}
              </button>
            }
            current={t("editTitle")}
          />
        }
        back={
          <button type="button" onClick={leave} className={backButtonClass}>
            <BackLabel>{t("back")}</BackLabel>
          </button>
        }
        icon="pencil"
        title={t("editTitle")}
        description={t("editDescription")}
      >
        <section aria-label={t("preview")} className="flex flex-col gap-2">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="flex items-center gap-2 font-display text-sm font-semibold">
              <Icon name="eye" className="size-4 text-brand-text" />
              {t("preview")}
            </h2>
            <p className="text-xs text-text-secondary">{t("previewHint")}</p>
          </div>
          {/* Önizleme yalnız görseldir: başlığı ve bağlantıları yardımcı teknolojiye ikinci kez okutulmaz. */}
          <div aria-hidden="true" inert>
            <ProfileHeader compact profile={{ ...profile, displayName: previewName, memberSince: profile.memberSince }} />
          </div>
        </section>
      </SettingsHeader>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-[15rem_minmax(0,1fr)]">
        <SettingsNav label={t("sectionsNav")} groups={navGroups} active={active} />

        <div className="flex min-w-0 flex-col gap-6">
          <ImagesCard profile={profile} onChange={setProfile} />

          <SettingsCard id={sectionSlug("info", locale)} icon={SECTION_ICONS.info} title={t("info")}>
            <div className="flex flex-col gap-5">
            <Field
              label={t("displayName")}
              htmlFor={ids.name}
              hint={t("displayNameHint")}
              error={nameError ? { id: ids.nameError, text: nameError } : null}
            >
              <input
                ref={nameInput}
                id={ids.name}
                className={cn(inputClass, nameError && "border-brand-text")}
                value={displayName}
                maxLength={DISPLAY_NAME_MAX}
                onChange={(event) => {
                  setDisplayName(event.target.value);
                  setNameError(null);
                }}
                aria-invalid={nameError ? true : undefined}
                aria-describedby={nameError ? ids.nameError : undefined}
              />
            </Field>

            <Field label={t("bio")} htmlFor={ids.bio} hint={t("bioCount", { count: Array.from(bio).length })}>
              <textarea
                id={ids.bio}
                className={cn(inputClass, "min-h-28 py-2")}
                value={bio}
                maxLength={BIO_MAX}
                onChange={(event) => setBio(event.target.value)}
              />
            </Field>

            <Field label={t("country")} htmlFor={ids.country} hint={t("countryHint")}>
              <div className="max-w-sm">
                <CountrySelect id={ids.country} value={country} onChange={setCountry} />
              </div>
            </Field>
            </div>
          </SettingsCard>

          <SettingsCard id={sectionSlug("prefs", locale)} icon={SECTION_ICONS.prefs} title={t("sections.prefs")}>
            <div className="flex flex-col gap-5">
            <PlayerTypePicker value={types} onChange={setTypes} />
            <OptionPicker
              label={t("genres")}
              hint={t("genresHint")}
              options={labels.genreOptions}
              value={genres}
              onChange={setGenres}
              max={MAX_FAVORITES}
            />
            <OptionPicker
              label={t("platforms")}
              hint={t("platformsHint")}
              options={labels.platformOptions}
              groups={labels.platformGroups}
              value={platforms}
              onChange={setPlatforms}
              max={MAX_FAVORITES}
            />
            </div>
          </SettingsCard>
        </div>
      </div>

      <div aria-live="polite" className="min-h-6">
        {fieldError ? (
          <p id={ids.hint} role="alert" className="text-sm text-brand-text">
            {fieldError}
          </p>
        ) : null}
        {message ? (
          <p role={message.kind === "error" ? "alert" : "status"} className={cn("text-sm", message.kind === "ok" ? "text-success" : "text-brand-text")}>
            {message.text}
          </p>
        ) : null}
      </div>

      {/* Kaydet çubuğu yalnız değişiklik varken sabitlenir; aksi halde sayfa içeriğini boş yere örtmez. */}
      <div
        className={cn(
          "flex flex-wrap items-center justify-between gap-3 rounded-panel border border-border bg-surface/95 px-4 py-3",
          dirty && "sticky bottom-4 z-10 shadow-popover backdrop-blur"
        )}
      >
        <p className={cn("text-sm", dirty ? "text-text-primary" : "text-text-secondary")} aria-live="polite">
          {dirty ? (
            <>
              <span aria-hidden="true" className="mr-2 inline-block size-2 rounded-full bg-primary align-middle" />
              {t("unsaved")} <span className="text-text-secondary">· {t("unsavedCount", { count: changed.length })}</span>
            </>
          ) : null}
        </p>
        <div className="flex flex-wrap gap-3">
          <button type="button" onClick={leave} className={buttonClass}>
            {t("cancel")}
          </button>
          <button
            type="submit"
            disabled={!dirty || busy}
            className="inline-flex min-h-10 items-center justify-center rounded-control bg-primary px-5 text-sm font-semibold text-primary-foreground transition-colors duration-150 hover:bg-secondary disabled:opacity-50"
          >
            {busy ? t("saving") : t("save")}
          </button>
        </div>
      </div>

      {dialog === "save" ? (
        <ConfirmDialog
          title={t("confirmSave.title")}
          description={t("confirmSave.body")}
          confirmLabel={busy ? t("saving") : t("confirmSave.confirm")}
          cancelLabel={t("confirmSave.cancel")}
          busy={busy}
          frame={<CardSnake initialDelayMs={250} />}
          onConfirm={() => void save()}
          onCancel={() => setDialog(null)}
        >
          <ul className="flex flex-wrap gap-2">
            {changed.map((field) => (
              <li key={field} className="rounded-full border border-border bg-surface-elevated px-3 py-1 text-xs font-medium">
                {t(`changed.${field}`)}
              </li>
            ))}
          </ul>
        </ConfirmDialog>
      ) : null}
      {dialog === "discard" ? (
        <ConfirmDialog
          tone="danger"
          title={t("confirmDiscard.title")}
          description={t("confirmDiscard.body")}
          confirmLabel={t("confirmDiscard.confirm")}
          cancelLabel={t("confirmDiscard.cancel")}
          frame={<CardSnake initialDelayMs={250} />}
          onConfirm={() => router.push("/profile")}
          onCancel={() => setDialog(null)}
        />
      ) : null}
    </form>
  );
}

/** Etiket, ipucu ve hata metni olan form alanı kabı; hata metni `role="alert"` ile ekran okuyucuya duyurulur. */
function Field({
  label,
  htmlFor,
  hint,
  error = null,
  children
}: {
  label: string;
  htmlFor: string;
  hint: string;
  error?: { id: string; text: string } | null;
  children: ReactNode;
}) {
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={htmlFor} className="text-sm font-medium">
        {label}
      </label>
      {children}
      <p className="text-xs text-text-secondary">{hint}</p>
      {error ? (
        <p id={error.id} role="alert" className="text-sm text-brand-text">
          {error.text}
        </p>
      ) : null}
    </div>
  );
}

/** Avatar ve kapak görseli yükleme/kaldırma kartı. Tür ve boyut önce istemcide denetlenir; kaldırma onay ister. */
function ImagesCard({ profile, onChange }: { profile: MyProfile; onChange: (profile: MyProfile) => void }) {
  const t = useTranslations("Profile");
  const locale = useLocale();
  const te = useTranslations("Profile.errors");
  const [busyKind, setBusyKind] = useState<ImageKind | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [confirmKind, setConfirmKind] = useState<ImageKind | null>(null);
  const name = profile.displayName ?? profile.username ?? "";

  async function upload(kind: ImageKind, file: File | undefined) {
    if (!file || busyKind) return;
    setError(null);
    if (!IMAGE_TYPES.includes(file.type)) {
      setError(te("unsupported"));
      return;
    }
    if (file.size > MAX_BYTES[kind]) {
      setError(te("tooLarge"));
      return;
    }
    setBusyKind(kind);
    try {
      onChange(await uploadMyImage(kind, file));
      emitProfileChanged();
    } catch (failure) {
      setError(te(errorKey(failure)));
    } finally {
      setBusyKind(null);
    }
  }

  async function remove(kind: ImageKind) {
    if (busyKind) return;
    setError(null);
    setBusyKind(kind);
    try {
      await removeMyImage(kind);
      onChange({ ...profile, [kind]: null });
      emitProfileChanged();
    } catch (failure) {
      setError(te(errorKey(failure)));
    } finally {
      setBusyKind(null);
    }
  }

  return (
    <SettingsCard id={sectionSlug("images", locale)} icon={SECTION_ICONS.images} title={t("images")}>
      {/* Kapak ve fotoğraf profildeki gibi üst üste gösterilir: kullanıcı sonucu yüklerken görür. */}
      <div className="relative">
        <div className="h-32 overflow-hidden rounded-panel border border-border bg-surface-elevated sm:h-44">
          {profile.cover ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={profile.cover.small} alt="" className="size-full object-cover" referrerPolicy="no-referrer" />
          ) : (
            <div aria-hidden="true" className="grid size-full place-items-center text-text-secondary">
              <Icon name="image" className="size-8 opacity-60" />
            </div>
          )}
        </div>
        <ProfileAvatar
          name={name}
          src={profile.avatar?.small ?? null}
          className="absolute -bottom-8 left-4 size-20 shrink-0 ring-4 ring-surface sm:left-6"
        />
      </div>
      <div className="mt-12 grid gap-4 sm:grid-cols-2">
        <div className="rounded-panel border border-border bg-surface-elevated/40 p-4">
          <p className="text-sm font-medium">{t("coverLabel")}</p>
          <ImageButtons
            kind="cover"
            hasImage={profile.cover !== null}
            busy={busyKind === "cover"}
            disabled={busyKind !== null}
            onPick={(file) => void upload("cover", file)}
            onRemove={() => setConfirmKind("cover")}
          />
        </div>
        <div className="rounded-panel border border-border bg-surface-elevated/40 p-4">
          <p className="text-sm font-medium">{t("avatarLabel")}</p>
          <ImageButtons
            kind="avatar"
            hasImage={profile.avatar !== null}
            busy={busyKind === "avatar"}
            disabled={busyKind !== null}
            onPick={(file) => void upload("avatar", file)}
            onRemove={() => setConfirmKind("avatar")}
          />
        </div>
      </div>
      <p className="mt-3 flex items-center gap-1.5 text-xs text-text-secondary">
        <Icon name="info" className="size-3.5 shrink-0" />
        {t("imageHint")}
      </p>
      <div aria-live="polite">
        {error ? (
          <p role="alert" className="mt-2 text-sm text-brand-text">
            {error}
          </p>
        ) : null}
      </div>
      {confirmKind ? (
        <ConfirmDialog
          tone="danger"
          title={t(`confirmRemove.${confirmKind}`)}
          description={t("confirmRemove.body")}
          confirmLabel={t("confirmRemove.confirm")}
          cancelLabel={t("confirmRemove.cancel")}
          busy={busyKind !== null}
          frame={<CardSnake initialDelayMs={250} />}
          onConfirm={() => void remove(confirmKind).finally(() => setConfirmKind(null))}
          onCancel={() => setConfirmKind(null)}
        />
      ) : null}
    </SettingsCard>
  );
}

/** Bir görsel türünün "Yükle/Değiştir" ve "Kaldır" düğmeleri; dosya seçici gizli bir `input` üzerinden açılır. */
function ImageButtons({
  kind,
  hasImage,
  busy,
  disabled,
  onPick,
  onRemove
}: {
  kind: ImageKind;
  hasImage: boolean;
  busy: boolean;
  disabled: boolean;
  onPick: (file: File | undefined) => void;
  onRemove: () => void;
}) {
  const t = useTranslations("Profile");
  const inputRef = useRef<HTMLInputElement>(null);
  return (
    <div className="mt-3 flex flex-wrap gap-2">
      <input
        ref={inputRef}
        type="file"
        accept={IMAGE_TYPES.join(",")}
        className="sr-only"
        tabIndex={-1}
        aria-hidden="true"
        onChange={(event) => {
          onPick(event.target.files?.[0]);
          event.target.value = "";
        }}
      />
      <button type="button" aria-disabled={disabled} onClick={() => !disabled && inputRef.current?.click()} className={buttonClass}>
        {busy ? t("uploading") : t(kind === "cover" ? "changeCover" : "changeAvatar")}
      </button>
      {hasImage ? (
        <button type="button" aria-disabled={disabled} onClick={() => !disabled && onRemove()} className={buttonClass}>
          {t("remove")}
        </button>
      ) : null}
    </div>
  );
}
