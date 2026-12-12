"use client";

import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Checkbox } from "@/shared/components/ui/checkbox";
import { DatePicker, type DatePickerLabels } from "@/shared/components/ui/date-picker";
import { DateTimePicker } from "@/shared/components/ui/date-time-picker";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { MultiSelect } from "@/shared/components/ui/multi-select";
import { OptionGroup } from "@/shared/components/ui/option-group";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { categoryLabel, useCategories } from "../hooks/use-card-context";
import { useAuthors, useGames } from "../hooks/use-directory";
import { useResource } from "../hooks/use-resource";
import { useViewer, type Viewer } from "../hooks/use-viewer";
import {
  LIMITS,
  hasIssues,
  isBlankText,
  todayIso,
  validateAltText,
  validateCampaign,
  validateSource,
  validateText,
  type CampaignIssue,
  type SourceDraft,
  type SourceIssue,
  type TextIssues
} from "../schemas/content.schema";
import { releasePendingImage } from "../schemas/image-validation";
import { statusOf } from "../services/content-errors";
import {
  SaveFailure,
  isDirty,
  isoToLocal,
  loadBaseline,
  otherLocale,
  saveContent,
  type EditorBaseline,
  type EditorDraft,
  type SaveStep
} from "../services/content-save";
import { CAMPAIGN_CATEGORY, CONTENT_LOCALES, type CategoryKind, type ContentLocale, type ContentType, type LocaleText } from "../types/content.types";
import { permissionsFor } from "./content-detail-screen";
import { ContentHeading } from "./content-frame";
import { ContentPreview } from "./content-preview";
import { ActionError, EmptyState, ErrorState, FieldError, SignInRequired, StatusBadge, TypeBadge, panel, useAuthorLabel, useImageAlt } from "./content-ui";
import { BodyEditor, TextAreaField, TextField, useIssueText } from "./editor-fields";
import { EventPicker } from "./event-picker";
import { GamePicker } from "./game-picker";
import { ImageManager } from "./image-manager";

type Mode = "news" | "announcement" | "edit";
const EMPTY_TEXT: LocaleText = { title: "", summary: "", body: "" };

let sourceSequence = 0;
const sourceKey = () => `source-${(sourceSequence += 1)}`;

function draftFrom(baseline: EditorBaseline | null, type: ContentType, locale: ContentLocale): EditorDraft {
  if (!baseline) {
    return {
      type,
      defaultLocale: locale,
      texts: { tr: { ...EMPTY_TEXT }, en: { ...EMPTY_TEXT } },
      categories: [],
      sources: [],
      gameId: "",
      eventId: "",
      pendingImages: [],
      removedImageIds: [],
      campaign: { enabled: false, startsAt: "", endsAt: "" }
    };
  }
  const detail = baseline.detail;
  const primary = detail.availableLocales[0] ?? detail.locale;
  const primaryText: LocaleText = { title: detail.title, summary: detail.summary ?? "", body: detail.body ?? "" };
  return {
    type: detail.type,
    defaultLocale: primary,
    texts: {
      [primary]: primaryText,
      [otherLocale(primary)]: baseline.translation ?? { ...EMPTY_TEXT }
    } as Record<ContentLocale, LocaleText>,
    categories: detail.categories.filter((code) => code !== CAMPAIGN_CATEGORY),
    sources: detail.sources.map((source) => ({ key: sourceKey(), title: source.title, url: source.url, date: source.date ?? "" })),
    gameId: detail.gameId ?? "",
    eventId: detail.eventId ?? "",
    pendingImages: [],
    removedImageIds: [],
    campaign: detail.campaign
      ? { enabled: true, startsAt: isoToLocal(detail.campaign.startsAt), endsAt: isoToLocal(detail.campaign.endsAt) }
      : { enabled: false, startsAt: "", endsAt: "" }
  };
}

type Issues = {
  texts: Record<ContentLocale, TextIssues>;
  sources: Record<string, SourceIssue>;
  campaign: CampaignIssue;
  categories: boolean;
  altText: boolean;
};

function collectIssues(draft: EditorDraft, forPublish: boolean, isAdmin: boolean): Issues {
  const second = otherLocale(draft.defaultLocale);
  const translationPresent = !isBlankText(draft.texts[second]);
  const texts = {
    [draft.defaultLocale]: validateText(draft.texts[draft.defaultLocale], { forPublish, required: true }),
    [second]: validateText(draft.texts[second], { forPublish: forPublish && translationPresent, required: false })
  } as Record<ContentLocale, TextIssues>;
  const today = todayIso();
  const sources = Object.fromEntries(
    draft.sources.map((source) => [source.key, validateSource(source, today)] as const).filter(([, issue]) => hasIssues(issue))
  );
  const campaign = isAdmin && draft.campaign.enabled ? validateCampaign(draft.campaign.startsAt, draft.campaign.endsAt) : {};
  const categoryLimit = LIMITS.categories - (draft.campaign.enabled ? 1 : 0);
  return {
    texts,
    sources,
    campaign,
    categories: draft.categories.length > categoryLimit,
    altText: draft.pendingImages.some((image) => validateAltText(image.altTr) || validateAltText(image.altEn))
  };
}

const anyIssue = (issues: Issues) =>
  CONTENT_LOCALES.some((locale) => hasIssues(issues.texts[locale])) ||
  hasIssues(issues.sources) ||
  hasIssues(issues.campaign) ||
  issues.categories ||
  issues.altText;

/**
 * Haber ve resmî duyuru oluşturma / düzenleme (CONT-13/14/16/17/18/20). Oturum ister; resmî duyuru yalnız yöneticiye açıktır.
 * Kaldırılmış içerik ve (yönetici olmayan için) kampanya içeriği düzenlenemez. Yetki kararı yine de sunucudadır.
 */
export function ContentEditorScreen({ mode, contentId }: { mode: Mode; contentId?: string }) {
  const t = useTranslations("Content.editor");
  const viewer = useViewer();
  const signedIn = viewer.status === "authenticated";
  const baseline = useResource(mode === "edit" && contentId && signedIn ? `baseline:${contentId}` : null, (signal) => loadBaseline(contentId!, signal));
  const heading = mode === "announcement" ? t("titleAnnouncement") : mode === "news" ? t("titleNews") : t("titleEdit");
  const description = mode === "announcement" ? t("descriptionAnnouncement") : mode === "news" ? t("descriptionNews") : t("descriptionEdit");

  let body: ReactNode;
  if (viewer.status === "loading" || baseline.loading) {
    body = (
      <p role="status" className="text-sm text-text-secondary">
        {t("loading")}
      </p>
    );
  } else if (!signedIn) {
    body = <SignInRequired title={t("signInTitle")} description={t("signInDescription")} />;
  } else if (mode === "announcement" && !viewer.isAdmin) {
    body = <Locked title={t("adminOnlyTitle")} description={t("adminOnlyDescription")} />;
  } else if (mode === "edit") {
    const status = baseline.error ? statusOf(baseline.error) : 0;
    if (status === 404 || status === 403) body = <Locked title={t("notFoundTitle")} description={t("notFoundDescription")} />;
    else if (baseline.error) body = <ErrorState error={baseline.error} retry={baseline.reload} />;
    else if (baseline.data) {
      const detail = baseline.data.detail;
      const can = permissionsFor(detail, viewer);
      if (!can.edit) {
        const reason = detail.status === "REMOVED" ? "removed" : detail.campaign && !viewer.isAdmin && can.remove ? "campaign" : "forbidden";
        body = <Locked title={t(`locked.${reason}.title`)} description={t(`locked.${reason}.description`)} contentId={detail.id} />;
      } else {
        body = <Editor initialBaseline={baseline.data} initialType={detail.type} viewer={viewer} />;
      }
    }
  } else {
    body = <Editor initialBaseline={null} initialType={mode === "announcement" ? "ANNOUNCEMENT" : "NEWS"} viewer={viewer} />;
  }

  return (
    <div>
      <ContentHeading title={heading} description={description} />
      {body}
    </div>
  );
}

function Locked({ title, description, contentId }: { title: string; description: string; contentId?: string }) {
  const t = useTranslations("Content.editor");
  return (
    <EmptyState icon="ban" title={title} description={description}>
      {contentId ? (
        <Link href={{ pathname: "/news/[contentId]", params: { contentId } }} className={buttonClass("secondary")}>
          {t("viewContent")}
        </Link>
      ) : null}
      <Link href="/news/mine" className={buttonClass("primary")}>
        {t("toMine")}
      </Link>
    </EmptyState>
  );
}

function useDateLabels(): DatePickerLabels & { hour: string; minute: string } {
  const t = useTranslations("Content.editor.datePicker");
  return {
    placeholder: t("placeholder"),
    open: t("open"),
    dialog: t("dialog"),
    today: t("today"),
    clear: t("clear"),
    prevMonth: t("prevMonth"),
    nextMonth: t("nextMonth"),
    month: t("month"),
    year: t("year"),
    invalid: t.raw("invalid") as string,
    hour: t("hour"),
    minute: t("minute")
  };
}

function Section({ id, icon, title, description, children }: { id: string; icon: IconName; title: string; description?: string; children: ReactNode }) {
  return (
    <section aria-labelledby={`${id}-title`} className={cn(panel, "p-4 sm:p-6")}>
      <h2 id={`${id}-title`} className="flex items-center gap-2.5 font-display text-lg font-semibold text-text-primary">
        <Icon name={icon} className="size-5 text-brand-text" />
        {title}
      </h2>
      {description ? <p className="mt-1 text-sm leading-6 text-text-secondary">{description}</p> : null}
      <div className="mt-5 space-y-5">{children}</div>
    </section>
  );
}

function Editor({ initialBaseline, initialType, viewer }: { initialBaseline: EditorBaseline | null; initialType: ContentType; viewer: Viewer }) {
  const t = useTranslations("Content.editor");
  const tLocale = useTranslations("Content.locale");
  const uiLocale = useLocale() as ContentLocale;
  const router = useRouter();
  const params = useSearchParams();
  const issueText = useIssueText();
  const imageAlt = useImageAlt();
  const authorLabel = useAuthorLabel();
  const dateLabels = useDateLabels();
  const tabsId = useId();
  const summaryRef = useRef<HTMLDivElement>(null);
  const { categories } = useCategories();

  const [baseline, setBaseline] = useState<EditorBaseline | null>(initialBaseline);
  const [draft, setDraft] = useState<EditorDraft>(() => draftFrom(initialBaseline, initialType, uiLocale));
  const [activeLocale, setActiveLocale] = useState<ContentLocale>(draft.defaultLocale);
  const [showIssues, setShowIssues] = useState(false);
  const [publishIntent, setPublishIntent] = useState(false);
  const [step, setStep] = useState<SaveStep | null>(null);
  const [failure, setFailure] = useState<SaveFailure | null>(null);
  const [notice, setNotice] = useState<string | null>(params.get("saved") === "1" ? t("saved") : null);
  const [featureAfterPublish, setFeatureAfterPublish] = useState(false);
  const leaving = useRef(false);

  const detail = baseline?.detail ?? null;
  const published = detail?.status === "PUBLISHED";
  const isNew = detail === null;
  const saving = step !== null;
  const dirty = isDirty(draft, baseline);
  const second = otherLocale(draft.defaultLocale);
  const isAdmin = viewer.isAdmin;

  const games = useGames([draft.gameId || null]);
  const authors = useAuthors([viewer.accountId]);

  // Kaydedilmemiş değişiklik varken sekme kapatma / yenileme uyarısı.
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => {
      if (leaving.current) return;
      event.preventDefault();
    };
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  // Bekleyen görsellerin yerel önizleme adresleri bileşen kapanınca bırakılır.
  const pendingRef = useRef(draft.pendingImages);
  useEffect(() => {
    pendingRef.current = draft.pendingImages;
  });
  useEffect(() => () => pendingRef.current.forEach(releasePendingImage), []);

  function update(change: Partial<EditorDraft>) {
    setDraft((previous) => ({ ...previous, ...change }));
    setNotice(null);
  }

  function updateText(locale: ContentLocale, field: keyof LocaleText, value: string) {
    setDraft((previous) => ({ ...previous, texts: { ...previous.texts, [locale]: { ...previous.texts[locale], [field]: value } } }));
    setNotice(null);
  }

  function updateSource(key: string, change: Partial<SourceDraft>) {
    update({ sources: draft.sources.map((source) => (source.key === key ? { ...source, ...change } : source)) });
  }

  // Hatalar ilk gönderim denemesinden sonra canlı gösterilir; yayın kuralı yalnız yayın niyetinde (ya da yayındaki içerikte) uygulanır.
  const issues = showIssues ? collectIssues(draft, publishIntent || published, isAdmin) : null;

  async function submit(publish: boolean) {
    if (saving) return;
    const checked = collectIssues(draft, publish || published, isAdmin);
    setShowIssues(true);
    setPublishIntent(publish);
    setFailure(null);
    setNotice(null);
    if (anyIssue(checked)) {
      requestAnimationFrame(() => summaryRef.current?.focus());
      return;
    }
    setStep("create");
    try {
      const id = await saveContent(draft, baseline, {
        isAdmin,
        publish,
        featureAfterPublish,
        onStep: setStep,
        onImageDone: ({ uploadedKey, deletedId }) =>
          setDraft((previous) => {
            const uploaded = previous.pendingImages.find((image) => image.key === uploadedKey);
            if (uploaded) releasePendingImage(uploaded);
            return {
              ...previous,
              pendingImages: previous.pendingImages.filter((image) => image.key !== uploadedKey),
              removedImageIds: previous.removedImageIds.filter((imageId) => imageId !== deletedId)
            };
          })
      });
      leaving.current = true;
      if (publish) {
        router.push({ pathname: "/news/[contentId]", params: { contentId: id } });
        return;
      }
      if (isNew) {
        router.replace({ pathname: "/news/edit/[contentId]", params: { contentId: id }, query: { saved: "1" } });
        return;
      }
      const next = await loadBaseline(id);
      leaving.current = false;
      setBaseline(next);
      setDraft(draftFrom(next, next.detail.type, uiLocale));
      setShowIssues(false);
      setPublishIntent(false);
      setNotice(t("saved"));
    } catch (error) {
      leaving.current = false;
      const failed = error instanceof SaveFailure ? error : new SaveFailure("text", error, baseline?.detail.id ?? null);
      setFailure(failed);
      // Kısmen yazılmış içerik: sunucu hâli yeniden okunur ki tekrar denemede yalnız kalan adımlar gönderilsin (yeniden oluşturulmaz).
      if (failed.contentId) {
        try {
          setBaseline(await loadBaseline(failed.contentId));
        } catch {
          /* Hata zaten gösteriliyor; sonraki denemede yeniden okunur. */
        }
      }
    } finally {
      setStep(null);
    }
  }

  const visibleRemote = (detail?.images ?? []).filter((image) => !draft.removedImageIds.includes(image.id));
  const categoryLimit = LIMITS.categories - (draft.campaign.enabled ? 1 : 0);
  // Konu ve platform aynı kategori listesinden gelir (tek sınır, tek doğrulama); yalnız seçim iki ayrı alanda yapılır.
  const kindOf = (code: string) => categories.find((category) => category.code === code)?.kind;
  const categoryOptions = (kind: CategoryKind) =>
    categories
      .filter((category) => category.kind === kind && category.code !== CAMPAIGN_CATEGORY)
      .map((category) => ({
        value: category.code,
        label: categoryLabel(category, uiLocale),
        disabled: !draft.categories.includes(category.code) && draft.categories.length >= categoryLimit
      }));
  const selectedOfKind = (kind: CategoryKind) => draft.categories.filter((code) => kindOf(code) === kind);
  // Kartlarda ilk kategori rozet olarak görünür; konu önce gelsin diye sıra konu → platform → (bilinmeyen kod) korunur.
  const setCategories = (kind: CategoryKind, value: string[]) => {
    const topics = kind === "TOPIC" ? value : selectedOfKind("TOPIC");
    const platforms = kind === "PLATFORM" ? value : selectedOfKind("PLATFORM");
    const other = draft.categories.filter((code) => kindOf(code) === undefined);
    update({ categories: [...topics, ...platforms, ...other] });
  };
  const categoryNames = draft.categories.flatMap((code) => {
    const category = categories.find((item) => item.code === code);
    return category ? [categoryLabel(category, uiLocale)] : [];
  });
  const firstRemote = visibleRemote[0];
  const firstPending = draft.pendingImages[0];
  const game = games(draft.gameId || null);
  const previewText = draft.texts[activeLocale];

  function onTabKey(event: KeyboardEvent<HTMLButtonElement>) {
    if (event.key !== "ArrowRight" && event.key !== "ArrowLeft" && event.key !== "Home" && event.key !== "End") return;
    event.preventDefault();
    // Sekme sırası [ana dil, çeviri]: Home ilk, End son sekmeye gider; iki sekmede oklar diğerine geçer.
    const target = event.key === "Home" ? draft.defaultLocale : event.key === "End" ? second : otherLocale(activeLocale);
    setActiveLocale(target);
    requestAnimationFrame(() => document.getElementById(`${tabsId}-tab-${target}`)?.focus());
  }

  function focusField(locale: ContentLocale | null, fieldId: string) {
    if (locale) setActiveLocale(locale);
    requestAnimationFrame(() => document.getElementById(fieldId)?.focus());
  }

  const summaryItems: Array<{ key: string; text: string; locale: ContentLocale | null; field: string }> = [];
  if (issues) {
    for (const locale of [draft.defaultLocale, second]) {
      for (const field of ["title", "summary", "body"] as const) {
        const issue = issues.texts[locale][field];
        if (issue) {
          summaryItems.push({
            key: `${locale}-${field}`,
            locale,
            field: `${field}-${locale}`,
            text: `${tLocale(locale)} · ${t(`fields.${field}`)}: ${issueText(issue, { max: LIMITS[field], min: field === "title" ? LIMITS.publishTitleMin : LIMITS.publishBodyMin })}`
          });
        }
      }
    }
    if (issues.categories) summaryItems.push({ key: "categories", locale: null, field: "content-categories", text: t("categoriesTooMany", { max: categoryLimit }) });
    if (issues.altText) summaryItems.push({ key: "alt", locale: null, field: "images-title", text: t("altInvalid") });
    for (const source of draft.sources) {
      if (issues.sources[source.key]) summaryItems.push({ key: source.key, locale: null, field: `${source.key}-title`, text: t("sourceInvalid") });
    }
    if (hasIssues(issues.campaign)) summaryItems.push({ key: "campaign", locale: null, field: "campaign-ends", text: t("campaignInvalid") });
  }

  const textIssue = (locale: ContentLocale, field: keyof LocaleText) => {
    const issue = issues?.texts[locale][field];
    return issueText(issue, { max: LIMITS[field], min: field === "title" ? LIMITS.publishTitleMin : LIMITS.publishBodyMin });
  };

  return (
    <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(22rem,30rem)]">
      <form
        noValidate
        className="min-w-0 space-y-6"
        aria-busy={saving}
        onSubmit={(event) => {
          event.preventDefault();
          void submit(false);
        }}
      >
        {summaryItems.length > 0 ? (
          <div ref={summaryRef} tabIndex={-1} role="alert" aria-labelledby="issue-summary-title" className={cn(panel, "border-s-2 border-s-primary p-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus")}>
            <h2 id="issue-summary-title" className="font-display font-semibold text-text-primary">
              {t("issueSummary", { count: summaryItems.length })}
            </h2>
            <ul className="mt-2 space-y-1 text-sm">
              {summaryItems.map((item) => (
                <li key={item.key}>
                  <a
                    href={`#${item.field}`}
                    className="text-brand-text underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
                    onClick={(event) => {
                      event.preventDefault();
                      focusField(item.locale, item.field);
                    }}
                  >
                    {item.text}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        ) : null}

        <Section id="basics" icon="fileText" title={t("sections.basics")} description={isNew ? t("sections.basicsNew") : t("sections.basicsEdit")}>
          {isNew && draft.type !== "ANNOUNCEMENT" ? (
            <OptionGroup<ContentType>
              legend={t("type.label")}
              name="content-type"
              value={draft.type}
              onChange={(type) => update({ type })}
              disabled={saving}
              options={[
                { value: "NEWS", label: t("type.NEWS"), hint: t("type.NEWSHint"), leading: <Icon name="newspaper" className="size-5" /> },
                { value: "USER_CONTENT", label: t("type.USER_CONTENT"), hint: t("type.USER_CONTENTHint"), leading: <Icon name="pencil" className="size-5" /> }
              ]}
            />
          ) : (
            <div className="flex flex-wrap items-center gap-2 text-sm text-text-secondary">
              <TypeBadge type={draft.type} />
              {detail ? <StatusBadge status={detail.status} /> : null}
              {!isNew ? <span>{t("type.fixed")}</span> : null}
            </div>
          )}
          {isNew ? (
            <OptionGroup<ContentLocale>
              legend={t("defaultLocale")}
              name="content-default-locale"
              value={draft.defaultLocale}
              disabled={saving}
              note={t("defaultLocaleHint")}
              onChange={(locale) => {
                update({ defaultLocale: locale });
                setActiveLocale(locale);
              }}
              options={CONTENT_LOCALES.map((locale) => ({
                value: locale,
                label: tLocale(locale),
                hint: t(`localeOption.${locale}`),
                leading: <span className="font-display text-sm font-bold uppercase">{locale}</span>
              }))}
            />
          ) : (
            <p className="text-sm text-text-secondary">{t("defaultLocaleFixed", { locale: tLocale(draft.defaultLocale) })}</p>
          )}
        </Section>

        <Section id="text" icon="pencil" title={t("sections.text")} description={t("sections.textDescription")}>
          <div role="tablist" aria-label={t("localeTabs")} className="flex gap-1 border-b border-border">
            {[draft.defaultLocale, second].map((locale) => {
              const selected = activeLocale === locale;
              const hasError = issues ? hasIssues(issues.texts[locale]) : false;
              return (
                <button
                  key={locale}
                  id={`${tabsId}-tab-${locale}`}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  aria-controls={`${tabsId}-panel-${locale}`}
                  tabIndex={selected ? 0 : -1}
                  onClick={() => setActiveLocale(locale)}
                  onKeyDown={onTabKey}
                  className={cn(
                    "-mb-px inline-flex min-h-11 items-center gap-2 border-b-2 px-4 text-sm font-semibold focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus",
                    selected ? "border-primary text-text-primary" : "border-transparent text-text-secondary hover:text-text-primary"
                  )}
                >
                  {tLocale(locale)}
                  <span className="text-xs font-normal text-text-secondary">{locale === draft.defaultLocale ? t("primaryTag") : t("translationTag")}</span>
                  {hasError ? (
                    <>
                      <Icon name="info" className="size-4 text-brand-text" />
                      <span className="sr-only">{t("tabHasIssues")}</span>
                    </>
                  ) : null}
                </button>
              );
            })}
          </div>
          {[draft.defaultLocale, second].map((locale) => {
            const primary = locale === draft.defaultLocale;
            const value = draft.texts[locale];
            return (
              <div key={locale} id={`${tabsId}-panel-${locale}`} role="tabpanel" aria-labelledby={`${tabsId}-tab-${locale}`} hidden={activeLocale !== locale} className="space-y-5">
                {!primary ? (
                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-control border border-border bg-surface-elevated px-3 py-2 text-sm text-text-secondary">
                    <p>{t("translationHint")}</p>
                    {!isBlankText(value) ? (
                      <button type="button" className={buttonClass("ghost", "sm")} disabled={saving} onClick={() => update({ texts: { ...draft.texts, [locale]: { ...EMPTY_TEXT } } })}>
                        <Icon name="trash" className="size-4" />
                        {t("clearTranslation")}
                      </button>
                    ) : null}
                  </div>
                ) : null}
                <TextField
                  id={`title-${locale}`}
                  lang={locale}
                  label={t("fields.title")}
                  value={value.title}
                  max={LIMITS.title}
                  required={primary}
                  optional={!primary}
                  disabled={saving}
                  error={textIssue(locale, "title")}
                  hint={t("titleHint", { min: LIMITS.publishTitleMin, max: LIMITS.title })}
                  onChange={(next) => updateText(locale, "title", next)}
                />
                <TextAreaField
                  id={`summary-${locale}`}
                  lang={locale}
                  label={t("fields.summary")}
                  value={value.summary}
                  max={LIMITS.summary}
                  optional
                  disabled={saving}
                  error={textIssue(locale, "summary")}
                  hint={t("summaryHint")}
                  onChange={(next) => updateText(locale, "summary", next)}
                />
                <BodyEditor
                  id={`body-${locale}`}
                  lang={locale}
                  label={t("fields.body")}
                  value={value.body}
                  max={LIMITS.body}
                  disabled={saving}
                  error={textIssue(locale, "body")}
                  hint={t("bodyHint", { min: LIMITS.publishBodyMin })}
                  onChange={(next) => updateText(locale, "body", next)}
                />
              </div>
            );
          })}
        </Section>

        <Section id="images" icon="image" title={t("sections.images")} description={t("sections.imagesDescription")}>
          <ImageManager
            title={draft.texts[draft.defaultLocale].title}
            remote={visibleRemote}
            pending={draft.pendingImages}
            disabled={saving}
            onAdd={(added) => update({ pendingImages: [...draft.pendingImages, ...added] })}
            onRemoveRemote={(imageId) => update({ removedImageIds: [...draft.removedImageIds, imageId] })}
            onRemovePending={(key) => {
              const image = draft.pendingImages.find((item) => item.key === key);
              if (image) releasePendingImage(image);
              update({ pendingImages: draft.pendingImages.filter((item) => item.key !== key) });
            }}
            onAlt={(key, locale, value) =>
              update({
                pendingImages: draft.pendingImages.map((image) => (image.key === key ? { ...image, [locale === "tr" ? "altTr" : "altEn"]: value } : image))
              })
            }
          />
          {draft.removedImageIds.length > 0 ? (
            <p className="flex flex-wrap items-center gap-2 text-sm text-text-secondary">
              {t("imagesRemoved", { count: draft.removedImageIds.length })}
              <button type="button" className={buttonClass("ghost", "sm")} disabled={saving} onClick={() => update({ removedImageIds: [] })}>
                {t("undoRemove")}
              </button>
            </p>
          ) : null}
        </Section>

        <Section id="classification" icon="tag" title={t("sections.classification")}>
          <fieldset className="min-w-0" aria-describedby="content-categories-hint">
            <legend className="mb-2 text-sm font-medium text-text-primary">{t("categories")}</legend>
            <div className="grid gap-4 sm:grid-cols-2">
              {(
                [
                  { kind: "TOPIC", id: "content-categories", label: t("categoryTopic"), placeholder: t("categoryTopicPlaceholder") },
                  { kind: "PLATFORM", id: "content-platforms", label: t("categoryPlatform"), placeholder: t("categoryPlatformPlaceholder") }
                ] as const
              ).map((field) => (
                <div key={field.kind} className="min-w-0">
                  <label id={`${field.id}-label`} className="mb-1.5 block text-xs font-semibold text-text-secondary">
                    {field.label}
                  </label>
                  <MultiSelect
                    id={field.id}
                    aria-labelledby={`${field.id}-label`}
                    aria-describedby="content-categories-hint"
                    options={categoryOptions(field.kind)}
                    value={selectedOfKind(field.kind)}
                    disabled={saving}
                    placeholder={field.placeholder}
                    onChange={(value) => setCategories(field.kind, value)}
                  />
                </div>
              ))}
            </div>
            <p id="content-categories-hint" className="mt-1.5 text-xs text-text-secondary">
              {t("categoriesHint", { count: draft.categories.length, max: categoryLimit })}
            </p>
            {issues?.categories ? <FieldError id="content-categories-error">{t("categoriesTooMany", { max: categoryLimit })}</FieldError> : null}
          </fieldset>
          <GamePicker label={t("game")} value={draft.gameId} onChange={(gameId) => update({ gameId })} disabled={saving} />
        </Section>

        <Section id="sources" icon="share" title={t("sections.sources")} description={t("sections.sourcesDescription", { max: LIMITS.sources })}>
          {draft.sources.length === 0 ? <p className="text-sm text-text-secondary">{t("sourcesEmpty")}</p> : null}
          {draft.sources.map((source, index) => {
            const issue = issues?.sources[source.key];
            return (
              <fieldset key={source.key} className="space-y-3 rounded-panel border border-border p-4">
                <legend className="px-1 text-sm font-semibold text-text-primary">{t("sourceLegend", { index: index + 1 })}</legend>
                <TextField
                  id={`${source.key}-title`}
                  label={t("sourceTitle")}
                  value={source.title}
                  max={LIMITS.sourceTitle}
                  required
                  disabled={saving}
                  error={issue?.title ? issueText(issue.title, { max: LIMITS.sourceTitle }) : null}
                  onChange={(title) => updateSource(source.key, { title })}
                />
                <TextField
                  id={`${source.key}-url`}
                  label={t("sourceUrl")}
                  type="url"
                  value={source.url}
                  max={LIMITS.sourceUrl}
                  required
                  disabled={saving}
                  placeholder="https://"
                  hint={t("sourceUrlHint")}
                  error={issue?.url ? t(`sourceUrlIssue.${issue.url}`, { max: LIMITS.sourceUrl }) : null}
                  onChange={(url) => updateSource(source.key, { url })}
                />
                <div className="max-w-xs">
                  <label htmlFor={`${source.key}-date`} className="mb-1.5 block text-sm font-medium text-text-primary">
                    {t("sourceDate")} <span className="text-xs font-normal text-text-secondary">({t("optional")})</span>
                  </label>
                  <DatePicker
                    id={`${source.key}-date`}
                    labels={dateLabels}
                    value={source.date}
                    max={todayIso()}
                    disabled={saving}
                    invalid={issue?.date ? true : undefined}
                    describedBy={issue?.date ? `${source.key}-date-error` : undefined}
                    onValueChange={(date) => updateSource(source.key, { date })}
                  />
                  {issue?.date ? <FieldError id={`${source.key}-date-error`}>{t("sourceDateFuture")}</FieldError> : null}
                </div>
                <button type="button" className={buttonClass("ghost", "sm")} disabled={saving} onClick={() => update({ sources: draft.sources.filter((item) => item.key !== source.key) })}>
                  <Icon name="trash" className="size-4" />
                  {t("removeSource", { index: index + 1 })}
                </button>
              </fieldset>
            );
          })}
          {draft.sources.length < LIMITS.sources ? (
            <button type="button" className={buttonClass("secondary", "sm")} disabled={saving} onClick={() => update({ sources: [...draft.sources, { key: sourceKey(), title: "", url: "", date: "" }] })}>
              <Icon name="plus" className="size-4" />
              {t("addSource")}
            </button>
          ) : (
            <p className="text-xs text-text-secondary">{t("sourcesFull", { max: LIMITS.sources })}</p>
          )}
        </Section>

        {isAdmin ? (
          <Section id="admin" icon="shield" title={t("sections.admin")} description={t("sections.adminDescription")}>
            {draft.type === "ANNOUNCEMENT" ? <EventPicker value={draft.eventId} onChange={(eventId) => update({ eventId })} disabled={saving} /> : null}
            <div className="space-y-4 rounded-panel border border-border p-4">
              <Checkbox
                label={t("campaign.enable")}
                hint={t("campaign.hint")}
                checked={draft.campaign.enabled}
                disabled={saving}
                onChange={(event) => update({ campaign: { ...draft.campaign, enabled: event.target.checked } })}
              />
              {draft.campaign.enabled ? (
                <div className="grid gap-4 sm:grid-cols-2">
                  <div>
                    <label htmlFor="campaign-starts" className="mb-1.5 block text-sm font-medium text-text-primary">
                      {t("campaign.startsAt")} <span className="text-xs font-normal text-text-secondary">({t("optional")})</span>
                    </label>
                    <DateTimePicker
                      id="campaign-starts"
                      labels={dateLabels}
                      defaultValue={draft.campaign.startsAt}
                      defaultTime="00:00"
                      disabled={saving}
                      invalid={issues?.campaign.startsAt ? true : undefined}
                      describedBy={issues?.campaign.startsAt ? "campaign-starts-error" : undefined}
                      onValueChange={(startsAt) => update({ campaign: { ...draft.campaign, startsAt } })}
                    />
                    {issues?.campaign.startsAt ? <FieldError id="campaign-starts-error">{t("campaign.afterEnd")}</FieldError> : null}
                  </div>
                  <div>
                    <label htmlFor="campaign-ends" className="mb-1.5 block text-sm font-medium text-text-primary">
                      {t("campaign.endsAt")}
                      <span aria-hidden="true" className="text-brand-text">
                        {" "}*
                      </span>
                    </label>
                    <DateTimePicker
                      id="campaign-ends"
                      labels={dateLabels}
                      defaultValue={draft.campaign.endsAt}
                      min={todayIso()}
                      disabled={saving}
                      invalid={issues?.campaign.endsAt ? true : undefined}
                      describedBy={issues?.campaign.endsAt ? "campaign-ends-error" : undefined}
                      onValueChange={(endsAt) => update({ campaign: { ...draft.campaign, endsAt } })}
                    />
                    {issues?.campaign.endsAt ? <FieldError id="campaign-ends-error">{t(`campaign.${issues.campaign.endsAt}`)}</FieldError> : null}
                  </div>
                </div>
              ) : null}
            </div>
            {!published ? (
              <Checkbox
                label={t("featureAfterPublish")}
                hint={t("featureAfterPublishHint")}
                checked={featureAfterPublish}
                disabled={saving}
                onChange={(event) => setFeatureAfterPublish(event.target.checked)}
              />
            ) : (
              <p className="text-sm text-text-secondary">{t("featureOnDetail")}</p>
            )}
          </Section>
        ) : null}

        <div className={cn(panel, "sticky bottom-3 z-20 flex flex-col gap-3 p-4 shadow-float sm:flex-row sm:items-center sm:justify-between")}>
          <div className="min-w-0 text-sm" aria-live="polite">
            {saving ? (
              <p role="status" className="flex items-center gap-2 font-semibold text-text-primary">
                <Icon name="refresh" className="size-4 motion-safe:animate-spin" />
                {t(`steps.${step}`)}
              </p>
            ) : notice ? (
              <p role="status" className="flex items-center gap-2 font-semibold text-success">
                <Icon name="check" className="size-4" />
                {notice}
              </p>
            ) : (
              <p className="text-text-secondary">{dirty ? t("unsaved") : isNew ? t("notSavedYet") : t("upToDate")}</p>
            )}
            {failure ? <ActionError error={failure.cause} operation={failure.operation} className="mt-2" /> : null}
            {failure?.contentId && initialBaseline === null ? <p className="mt-1 text-xs text-text-secondary">{t("partialSaved")}</p> : null}
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Link
              href={detail ? { pathname: "/news/[contentId]", params: { contentId: detail.id } } : "/news/mine"}
              className={buttonClass("ghost", "md")}
            >
              {t("cancel")}
            </Link>
            {!published ? (
              <button type="submit" className={buttonClass("secondary", "md")} disabled={saving} aria-busy={saving}>
                <Icon name="fileText" className="size-4" />
                {t("saveDraft")}
              </button>
            ) : null}
            <button
              type="button"
              className={buttonClass("primary", "md")}
              disabled={saving || (published && !dirty)}
              aria-busy={saving}
              onClick={() => void (published ? submit(false) : submit(true))}
            >
              <Icon name={published ? "check" : "send"} className="size-4" />
              {published ? t("saveChanges") : draft.type === "ANNOUNCEMENT" ? t("publishAnnouncement") : t("publish")}
            </button>
          </div>
        </div>
      </form>

      <aside aria-label={t("previewAside")} className="min-w-0 xl:sticky xl:top-24 xl:self-start">
        <ContentPreview
          model={{
            type: draft.type,
            locale: activeLocale,
            text: previewText,
            categories: categoryNames,
            coverSrc: firstRemote?.src ?? firstPending?.url ?? null,
            coverAlt: firstRemote
              ? imageAlt(firstRemote, previewText.title)
              : imageAlt(firstPending ? { altTr: firstPending.altTr, altEn: firstPending.altEn } : null, previewText.title),
            imageCount: visibleRemote.length + draft.pendingImages.length,
            gameTitle: game.state === "found" ? game.value.title : null,
            authorName: authorLabel(authors(viewer.accountId))
          }}
        />
        <p className="mt-3 text-xs leading-5 text-text-secondary">{t("previewNote")}</p>
      </aside>
    </div>
  );
}
