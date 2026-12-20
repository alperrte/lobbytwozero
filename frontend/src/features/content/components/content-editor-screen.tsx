"use client";

import { useDeferredValue, useEffect, useId, useRef, useState, type ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Checkbox } from "@/shared/components/ui/checkbox";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { DatePicker, type DatePickerLabels } from "@/shared/components/ui/date-picker";
import { DateTimePicker } from "@/shared/components/ui/date-time-picker";
import { Icon } from "@/shared/components/ui/icons";
import { MultiSelect } from "@/shared/components/ui/multi-select";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { categoryLabel, useCategories } from "../hooks/use-card-context";
import { useAuthors, useGames } from "../hooks/use-directory";
import { useResource } from "../hooks/use-resource";
import { useViewer, type Viewer } from "../hooks/use-viewer";
import {
  LIMITS,
  categoryLimit,
  hasIssues,
  isBlankSource,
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
import { deleteContent, fetchLatestDraft } from "../services/content-api";
import { statusOf } from "../services/content-errors";
import { permissionsFor } from "../services/content-permissions";
import {
  SaveFailure,
  baselineFrom,
  isDirty,
  isoToLocal,
  loadBaseline,
  otherLocale,
  saveContent,
  textOf,
  type EditorBaseline,
  type EditorDraft,
  type SaveStep
} from "../services/content-save";
import { CAMPAIGN_CATEGORY, CATEGORY_KINDS, type ContentLocale, type ContentType, type LocaleText } from "../types/content.types";
import { ContentPreview } from "./content-preview";
import { ActionError, EmptyState, ErrorState, FieldError, SignInRequired, StatusBadge, TypeBadge, roundedScope, useAuthorLabel, useImageAlt } from "./content-ui";
import { NewsBodyField, TextAreaField, TextField, useIssueText } from "./editor-fields";
import { EventPicker } from "./event-picker";
import { GamePicker } from "./game-picker";
import { ImageManager } from "./image-manager";
import { NewsPublishOverlay } from "./news-publish-overlay";

/** Editör kipi: yeni haber, yeni resmî duyuru (yalnız yönetici) ya da mevcut içeriği düzenleme. */
type Mode = "news" | "announcement" | "edit";
/** Açılış verisi: düzenlenecek kayıt (yeni içerikte `null`) ve son taslağın okunamadığı bilgisi. */
type StartState = { baseline: EditorBaseline | null; draftUnavailable: boolean };
const EMPTY_TEXT: LocaleText = { title: "", summary: "", body: "" };

// Kaynak satırlarına kararlı React anahtarı verilir (satır silinince alanlar karışmasın).
let sourceSequence = 0;
const sourceKey = () => `source-${(sourceSequence += 1)}`;
const blankSource = (): SourceDraft => ({ key: sourceKey(), title: "", url: "" });
/** Kaynak alanları her zaman görünür: kayıtlı kaynak yoksa bir boş satır açılır (boş satır doğrulanmaz ve kaydedilmez). */
const withVisibleSource = (sources: SourceDraft[]): SourceDraft[] => (sources.length > 0 ? sources : [blankSource()]);

/** Oval eylem düğmeleri (Topluluk gönderi formuyla aynı yükseklik). */
const pill = (variant: "primary" | "secondary" | "ghost") => cn(buttonClass(variant, "md"), "h-11 rounded-full px-5");

/**
 * Sunucu hâlinden (ya da boş formdan) düzenlenebilir taslağı kurar. Yeni içerikte metin arayüz dilinde başlar. Kayıtlı içerikte
 * ana dil `availableLocales[0]`'dır; ikinci dilin metni formda düzenlenmez, yalnız mevcut çeviriyi korumak için taslakta taşınır.
 * Eski kayıtlarda kaynak tarihi kaynak satırındaki `date` alanından okunur (haber başına tek tarih alanı yoksa).
 */
function draftFrom(baseline: EditorBaseline | null, type: ContentType, locale: ContentLocale): EditorDraft {
  if (!baseline) {
    return {
      type,
      defaultLocale: locale,
      texts: { tr: { ...EMPTY_TEXT }, en: { ...EMPTY_TEXT } },
      categories: [],
      sources: [blankSource()],
      sourcePublicationDate: "",
      gameId: "",
      eventId: "",
      pendingImages: [],
      removedImageIds: [],
      campaign: { enabled: false, startsAt: "", endsAt: "" }
    };
  }
  const detail = baseline.detail;
  const primary = detail.availableLocales[0] ?? detail.locale;
  return {
    type: detail.type,
    defaultLocale: primary,
    texts: {
      [primary]: textOf(detail),
      [otherLocale(primary)]: baseline.translation ?? { ...EMPTY_TEXT }
    } as Record<ContentLocale, LocaleText>,
    categories: detail.categories.filter((code) => code !== CAMPAIGN_CATEGORY),
    sources: withVisibleSource(detail.sources.map((source) => ({ key: sourceKey(), title: source.title ?? "", url: source.url ?? "" }))),
    sourcePublicationDate: detail.sourcePublicationDate ?? detail.sources.find((source) => source.date)?.date ?? "",
    gameId: detail.gameId ?? "",
    eventId: detail.eventId ?? "",
    pendingImages: [],
    removedImageIds: [],
    campaign: detail.campaign
      ? { enabled: true, startsAt: isoToLocal(detail.campaign.startsAt), endsAt: isoToLocal(detail.campaign.endsAt) }
      : { enabled: false, startsAt: "", endsAt: "" }
  };
}

/** Alan başına doğrulama sonucu; yalnız hatalı alanlar dolu gelir. `sources` kaynak satırı anahtarıyla eşlenir. */
type Issues = {
  texts: Record<ContentLocale, TextIssues>;
  sources: Record<string, SourceIssue>;
  sourcePublicationDate: boolean;
  campaign: CampaignIssue;
  categories: boolean;
  altText: boolean;
};

/**
 * Yayın/taslak doğrulaması (sunucu kurallarıyla aynı; asıl karar `ContentPublishRules`). Taslak kaydında yalnız başlık
 * zorunludur. Yayında başlık ≥ 5; gövde ≥ 30 karakter — ama en az bir görsel varsa (yüklü ya da yüklenecek) gövde alt sınırı
 * yoktur. Silinmek üzere işaretlenmiş görsel sayılmaz (sunucu da silinmiş görseli saymaz).
 *
 * Editörde çeviri bölümü yoktur: ikinci dilin metni yalnız mevcut kaydı korumak için taslakta taşınır, formda düzenlenmez ve
 * kaydetmede değişmediği için gönderilmez; bu yüzden burada doğrulanmaz. Kampanya yalnız yöneticinin resmî duyurusunda denetlenir.
 */
export function collectIssues(draft: EditorDraft, forPublish: boolean, isAdmin: boolean, hasImage: boolean): Issues {
  const second = otherLocale(draft.defaultLocale);
  const texts = {
    [draft.defaultLocale]: validateText(draft.texts[draft.defaultLocale], { forPublish, required: true, hasImage }),
    [second]: {}
  } as Record<ContentLocale, TextIssues>;
  const today = todayIso();
  const sources = Object.fromEntries(
    draft.sources.map((source) => [source.key, validateSource(source)] as const).filter(([, issue]) => hasIssues(issue))
  );
  const campaign = isAdmin && draft.type === "ANNOUNCEMENT" && draft.campaign.enabled ? validateCampaign(draft.campaign.startsAt, draft.campaign.endsAt) : {};
  return {
    texts,
    sources,
    sourcePublicationDate: Boolean(draft.sourcePublicationDate && draft.sourcePublicationDate > today),
    campaign,
    categories: draft.categories.length > categoryLimit(draft.campaign.enabled),
    altText: draft.pendingImages.some((image) => validateAltText(image.altTr) || validateAltText(image.altEn))
  };
}

/** Herhangi bir alanda hata var mı (gönderim engellenir ve ilk hatalı alana odaklanılır). */
const anyIssue = (issues: Issues) =>
  Object.values(issues.texts).some(hasIssues) || hasIssues(issues.sources) || issues.sourcePublicationDate || hasIssues(issues.campaign) || issues.categories || issues.altText;

/**
 * "Haber Paylaş" (ve yönetim panelindeki resmî duyuru) editörü. Topluluk gönderi formuyla aynı yapı: tek kart içinde başlıklı
 * bölümler, oval alanlar ve düğmeler, sağda canlı önizleme.
 *
 * Taslak davranışı: otomatik kayıt YOKTUR. "Taslak oluştur" taslağı sunucuya kaydeder; Haber Paylaş yeniden açıldığında
 * kullanıcının en son kaydettiği kendi taslağı (`GET /me/contents/latest-draft`) otomatik yüklenir. Kaydedilmeden sayfadan
 * çıkılırsa o değişiklikler tutulmaz. Paylaşınca taslak yayımlanmış habere dönüşür (aktif taslak kalmaz). Taslak yalnız
 * kullanıcının onayıyla silinir. Başkasının taslağına hiçbir yoldan erişilmez (sunucu yalnız kendi taslağını döndürür).
 *
 * Performans: oyun listesi açılışta istenmez (yalnız oyun aramasında, gecikmeli ve iptal edilebilir); kategori kataloğu
 * sayfa başına tek istektir; önizleme ertelenmiş değerle çizilir, yazarken giriş alanları önceliklidir.
 *
 * Kipler: `news` yeni haber (son taslağı yükler), `edit` mevcut içerik (`contentId` ile sunucu hâlini okur), `announcement`
 * resmî duyuru (yalnız yönetici; arayüz denetimi ipucudur, yetki content-service'tedir). `simpleAnnouncement` Topluluk
 * içindeki sade duyuru formudur (özet, kaynak ve sınıflandırma yok, yayımlama onaylı). `embedded` yönetim panelinde başlığı
 * görünür bırakır ve geri bağlantısını kaldırır; `onPublished` verilirse yayımlanınca sayfadan ayrılmak yerine çağrılır.
 */
export function ContentEditorScreen({
  mode,
  contentId,
  embedded = false,
  simpleAnnouncement = false,
  onPublished
}: {
  mode: Mode;
  contentId?: string;
  embedded?: boolean;
  simpleAnnouncement?: boolean;
  /** Yayımlanınca sayfadan ayrılmak yerine çağrılır (yönetim paneli: panelde kalınır). */
  onPublished?: (contentId: string) => void;
}) {
  const t = useTranslations("Content.editor");
  const viewer = useViewer();
  const signedIn = viewer.status === "authenticated";
  const type = mode === "announcement" ? "ANNOUNCEMENT" : "NEWS";
  // Yetkisiz ya da oturumsuz kullanıcı için hiç istek atılmaz (anahtar `null`); ekran ilgili durum mesajını gösterir.
  const allowed = signedIn && (mode !== "announcement" || viewer.isAdmin);
  // Açılış verisi: düzenlemede kayıt, yeni haberde kullanıcının son taslağı, sade duyuruda boş form. Anahtara hesap kimliği
  // girer; hesap değişirse başkasının taslağı görünmez.
  const start = useResource<StartState>(
    !allowed ? null : mode === "edit" ? `baseline:${contentId}` : simpleAnnouncement ? `new-announcement:${viewer.accountId}` : `latest-draft:${type}:${viewer.accountId}`,
    async (signal) => {
      if (mode === "edit") return { baseline: await loadBaseline(contentId!, signal), draftUnavailable: false };
      if (simpleAnnouncement) return { baseline: null, draftUnavailable: false };
      // Son taslak yalnız bir kolaylıktır: okunamazsa (ağ/sunucu hatası) form yine açılır ve kullanıcıya bildirilir; yeni
      // içerik oluşturmak engellenmez. İptal (sayfadan ayrılma) yeniden fırlatılır.
      try {
        const latest = await fetchLatestDraft(type, signal);
        return { baseline: latest ? await baselineFrom(latest, signal) : null, draftUnavailable: false };
      } catch (error) {
        if (signal.aborted) throw error;
        return { baseline: null, draftUnavailable: true };
      }
    }
  );
  const heading = mode === "announcement" ? t("titleAnnouncement") : mode === "news" ? t("titleNews") : t("titleEdit");

  // Hangi durumun çizileceği sırayla belirlenir: yükleniyor, oturumsuz, yönetici değil, okuma hatası, ardından kilitli ya da form.
  let body: ReactNode;
  if (viewer.status === "loading" || start.loading) {
    body = (
      <p role="status" className="text-sm text-text-secondary">
        {t("loading")}
      </p>
    );
  } else if (!signedIn) {
    body = <SignInRequired title={t("signInTitle")} description={t("signInDescription")} />;
  } else if (mode === "announcement" && !viewer.isAdmin) {
    body = <Locked title={t("adminOnlyTitle")} description={t("adminOnlyDescription")} />;
  } else if (start.error) {
    const status = statusOf(start.error);
    body =
      status === 404 || status === 403 ? (
        <Locked title={t("notFoundTitle")} description={t("notFoundDescription")} />
      ) : (
        <ErrorState error={start.error} retry={start.reload} />
      );
  } else if (start.data !== undefined) {
    const { baseline, draftUnavailable } = start.data;
    // Düzenleme yetkisi yoksa form açılmaz; neden (kaldırılmış, kampanyalı, yetkisiz) ayrı mesajla anlatılır.
    const can = baseline ? permissionsFor(baseline.detail, viewer) : null;
    if (baseline && can && !can.edit) {
      const detail = baseline.detail;
      const reason = detail.status === "REMOVED" ? "removed" : detail.campaign && !viewer.isAdmin && can.remove ? "campaign" : "forbidden";
      body = <Locked title={t(`locked.${reason}.title`)} description={t(`locked.${reason}.description`)} contentId={detail.id} />;
    } else {
      // `key` farklı içeriğe geçişte (ya da taslak silinip boş forma dönüşte) Editör durumunu sıfırlar.
      body = (
        <Editor
          key={baseline?.detail.id ?? "new"}
          initialBaseline={baseline}
          initialType={baseline?.detail.type ?? type}
          viewer={viewer}
          mode={mode}
          embedded={embedded}
          simpleAnnouncement={simpleAnnouncement}
          onDraftDeleted={start.reload}
          onPublished={onPublished}
          draftUnavailable={draftUnavailable}
        />
      );
    }
  }

  // Sayfada büyük başlık gösterilmez (ekran okuyucu için kalır); geri bağlantısı haber detayındaki "Haberlere dön"
  // bağlantısı gibi sol üsttedir. Yönetim panelinde (`embedded`) bölüm başlığı görünür kalır, geri bağlantısı çizilmez.
  return (
    <div className={roundedScope}>
      {embedded ? (
        <h1 className="mb-4 font-display text-xl font-bold text-text-primary">{heading}</h1>
      ) : (
        <>
          <h1 className="sr-only">{heading}</h1>
          <nav aria-label={t("backNav")} className="mb-4">
            <Link
              href="/community/news"
              className="inline-flex min-h-11 items-center gap-1.5 rounded-control text-sm font-medium text-text-secondary hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Icon name="arrowLeft" className="size-4 shrink-0" />
              {t("backToNews")}
            </Link>
          </nav>
        </>
      )}
      {body}
    </div>
  );
}

/** Düzenlenemeyen durumun boş ekranı: neden anlatılır, (içerik varsa) görüntüleme ve haberlere dönüş bağlantıları verilir. */
function Locked({ title, description, contentId }: { title: string; description: string; contentId?: string }) {
  const t = useTranslations("Content.editor");
  return (
    <EmptyState icon="ban" title={title} description={description}>
      {contentId ? (
        <Link href={{ pathname: "/community/news/[contentId]", params: { contentId } }} className={pill("secondary")}>
          {t("viewContent")}
        </Link>
      ) : null}
      <Link href="/community/news" className={pill("primary")}>
        {t("backToNews")}
      </Link>
    </EmptyState>
  );
}

/** Ortak tarih seçicilerinin metinleri (`Content.editor.datePicker`); tarih ve tarih-saat seçici aynı etiketleri paylaşır. */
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

/** Topluluk formundaki bölüm başlığıyla aynı: kırmızı çizgi + başlık, altında kısa ipucu. */
function FormSection({ id, title, hint, children }: { id?: string; title: string; hint?: string; children: ReactNode }) {
  return (
    <section aria-labelledby={id ? `${id}-title` : undefined} className="space-y-3">
      <div>
        <div className="flex items-center gap-2">
          <span aria-hidden="true" className="h-3.5 w-1 rounded-full bg-primary" />
          <h2 id={id ? `${id}-title` : undefined} className="font-display text-sm font-semibold text-text-primary">
            {title}
          </h2>
        </div>
        {hint ? <p className="mt-1 ps-3 text-xs leading-5 text-text-secondary">{hint}</p> : null}
      </div>
      {children}
    </section>
  );
}

/**
 * Düzenleme formu ve canlı önizleme. Form durumunun tek kaynağı `draft`'tır; sunucudaki son hâl `baseline`'dır ve kaydetme yalnız
 * ikisi arasındaki farkı gönderir (`saveContent`). Kaydetme sırasında adım adım ilerleme (`step`) gösterilir; bir adım başarısız
 * olursa sunucu hâli yeniden okunur, böylece tekrar denemede içerik yeniden oluşturulmaz ve yalnız kalan adımlar gider.
 */
function Editor({
  initialBaseline,
  initialType,
  viewer,
  mode,
  embedded,
  simpleAnnouncement,
  onDraftDeleted,
  onPublished,
  draftUnavailable = false
}: {
  initialBaseline: EditorBaseline | null;
  initialType: ContentType;
  viewer: Viewer;
  mode: Mode;
  embedded: boolean;
  simpleAnnouncement: boolean;
  onDraftDeleted: () => void;
  onPublished?: (contentId: string) => void;
  /** Son taslak okunamadı: boş form açılır, durum satırında bildirilir. */
  draftUnavailable?: boolean;
}) {
  const t = useTranslations("Content.editor");
  const tFilters = useTranslations("Content.filters");
  const uiLocale = useLocale() as ContentLocale;
  const router = useRouter();
  const issueText = useIssueText();
  const imageAlt = useImageAlt();
  const authorLabel = useAuthorLabel();
  const dateLabels = useDateLabels();
  const formId = useId();
  const formRef = useRef<HTMLFormElement>(null);
  const { categories } = useCategories();

  // `baseline`: sunucudaki son hâl (yeni içerikte `null`); `draft`: formun anlık değeri.
  const [baseline, setBaseline] = useState<EditorBaseline | null>(initialBaseline);
  const [draft, setDraft] = useState<EditorDraft>(() => draftFrom(initialBaseline, initialType, uiLocale));
  // Hatalar ilk gönderim denemesinden sonra görünür; `publishIntent` yayın kuralının (başlık/gövde alt sınırı) uygulanıp
  // uygulanmayacağını belirler. `step` doluyken kayıt sürüyor demektir.
  const [showIssues, setShowIssues] = useState(false);
  const [publishIntent, setPublishIntent] = useState(false);
  const [step, setStep] = useState<SaveStep | null>(null);
  const [failure, setFailure] = useState<SaveFailure | null>(null);
  const [notice, setNotice] = useState<string | null>(
    initialBaseline && initialBaseline.detail.status === "DRAFT" && mode !== "edit" ? t("draftRestored") : null
  );
  // Son taslak okunamadıysa bir kez gösterilen uyarı (başarı bildirimi gibi görünmez); ilk kayıtla kalkar.
  const [draftWarning, setDraftWarning] = useState(draftUnavailable);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [confirmPublish, setConfirmPublish] = useState(false);
  const removeDraft = useAction(deleteContent);
  // `leaving`: kayıt başarıyla bitti ve sayfadan ayrılınıyor (uyarı ve çift gönderim kapanır). `savingRef`: state güncellemesini
  // beklemeden eşzamanlı ikinci gönderimi engeller (çift tıklama, Enter tekrarı).
  const leaving = useRef(false);
  const savingRef = useRef(false);

  const detail = baseline?.detail ?? null;
  const published = detail?.status === "PUBLISHED";
  const savedDraft = detail?.status === "DRAFT";
  const saving = step !== null;
  // Kaydedilmemiş değişiklik var mı (durum satırı, sayfadan ayrılma uyarısı ve "değişiklikleri kaydet" düğmesi için).
  const dirty = isDirty(draft, baseline);
  // Yalnız arayüz ipucu: kampanya ve etkinlik alanlarını gösterir; yetki content-service'tedir.
  const isAdmin = viewer.isAdmin;

  // Seçili oyunun adı ve yazarın kartı önizleme için okunur (toplu uç, kimlik başına istek yok).
  const games = useGames([draft.gameId || null]);
  const authors = useAuthors([viewer.accountId]);

  // Kaydedilmemiş değişiklik varken sekme kapatma / yenileme uyarısı (değişiklikler otomatik kaydedilmez).
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => {
      if (leaving.current) return;
      event.preventDefault();
    };
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  // Bekleyen görsellerin yerel önizleme adresleri bileşen kapanınca bırakılır. Temizlik işlevi yalnız kapanışta çalışır, ama o
  // anki güncel listeyi görmelidir; bu yüzden liste her render'da ref'e yazılır.
  const pendingRef = useRef(draft.pendingImages);
  useEffect(() => {
    pendingRef.current = draft.pendingImages;
  });
  useEffect(() => () => pendingRef.current.forEach(releasePendingImage), []);

  // Bütün güncellemeler önceki duruma göre yapılır: geri çağrılar taslak metnine bağlı değildir, bu yüzden yazarken görsel,
  // kategori ve oyun alanları yeniden çizilmez (React Compiler bileşen ve geri çağrıları önbelleğe alır).
  function update(change: Partial<EditorDraft> | ((previous: EditorDraft) => Partial<EditorDraft>)) {
    setDraft((previous) => ({ ...previous, ...(typeof change === "function" ? change(previous) : change) }));
    setNotice(null);
  }

  /** Tek dilin tek metin alanını günceller (sayaç ve doğrulama bu değerden hesaplanır). */
  function updateText(locale: ContentLocale, field: keyof LocaleText, value: string) {
    setDraft((previous) => ({ ...previous, texts: { ...previous.texts, [locale]: { ...previous.texts[locale], [field]: value } } }));
    setNotice(null);
  }

  /** Kaynak satırını anahtarıyla bulup değiştirir (satır sırası değişse de doğru satır güncellenir). */
  function updateSource(key: string, change: Partial<SourceDraft>) {
    update((previous) => ({ sources: previous.sources.map((source) => (source.key === key ? { ...source, ...change } : source)) }));
  }

  // Silinmek üzere işaretlenen sunucu görselleri listeden düşer ve gövde alt sınırı hesabına katılmaz (sunucu da saymaz).
  const visibleRemote = (detail?.images ?? []).filter((image) => !draft.removedImageIds.includes(image.id));
  const hasImage = visibleRemote.length + draft.pendingImages.length > 0;

  // Hatalar ilk gönderim denemesinden sonra canlı gösterilir; yayın kuralı yalnız yayın niyetinde (ya da yayındaki içerikte).
  const issues = showIssues ? collectIssues(draft, publishIntent || published, isAdmin, hasImage) : null;

  /**
   * Gönderim öncesi ortak doğrulama: hataları görünür yapar, önceki kayıt hatasını temizler ve hata varsa ilk hatalı alana
   * odaklanır (genel hata kutusu yoktur, hata metni alanın altındadır). `forPublish` yayın kuralının uygulanıp uygulanmayacağını,
   * `intent` yayın niyetini belirler. Hata yoksa `true` döner.
   */
  function validate(forPublish: boolean, intent: boolean): boolean {
    const checked = collectIssues(draft, forPublish, isAdmin, hasImage);
    setShowIssues(true);
    setPublishIntent(intent);
    setFailure(null);
    if (!anyIssue(checked)) return true;
    // İki kare beklenir: hata işaretleri (`aria-invalid`) çizildikten sonra ilk hatalı alan bulunur.
    requestAnimationFrame(() => requestAnimationFrame(focusFirstInvalid));
    return false;
  }

  /** "Paylaş" düğmesi: yayın kuralı geçerliyse önce onay diyaloğu açılır (gerçek kayıt onaydan sonra `submit(true)` ile). */
  function requestPublish() {
    if (savingRef.current || leaving.current) return;
    if (validate(true, true)) setConfirmPublish(true);
  }

  /**
   * Kaydet / yayımla. `publish` false ise taslak kaydıdır (yalnız başlık zorunlu); yayındaki içerikte her kayıtta yayın kuralları
   * uygulanır. Başarıda yayımlanmışsa sayfadan ayrılınır, taslaksa aynı sayfada sunucu hâli yeniden okunur.
   */
  async function submit(publish: boolean) {
    if (savingRef.current || leaving.current) return;
    setNotice(null);
    setDraftWarning(false);
    if (!validate(publish || published, publish)) return;
    savingRef.current = true;
    setStep("create");
    try {
      const id = await saveContent(draft, baseline, {
        isAdmin,
        publish,
        featureAfterPublish: false,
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
      if (publish || published) {
        if (onPublished) {
          onPublished(id);
          return;
        }
        router.push(publish && (draft.type === "NEWS" || simpleAnnouncement) ? "/community/news" : { pathname: "/community/news/[contentId]", params: { contentId: id } });
        return;
      }
      // "Taslak oluştur": aynı sayfada kalınır; sunucu hâli yeniden okunur ve sonraki kayıt aynı taslağı günceller.
      const next = await loadBaseline(id);
      leaving.current = false;
      setBaseline(next);
      setDraft(draftFrom(next, next.detail.type, uiLocale));
      setShowIssues(false);
      setPublishIntent(false);
      setNotice(t("draftSaved"));
    } catch (error) {
      leaving.current = false;
      setStep(null);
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
      savingRef.current = false;
      setStep(null);
    }
  }

  /** Kayıtlı taslağı onaydan sonra siler; başarıda ekran boş forma (ya da bir önceki taslağa) döner. */
  async function onDeleteDraft() {
    if (!detail) return;
    const result = await removeDraft.run(detail.id);
    if (result.ok) {
      leaving.current = true;
      setConfirmDelete(false);
      onDraftDeleted();
    }
  }

  // Kampanyalı duyuruda kampanya kategorisi sınıra sayıldığı için seçilebilir sayı bir azalır; sınıra ulaşınca seçili olmayanlar kilitlenir.
  const selectableLimit = categoryLimit(draft.campaign.enabled);
  // Katalogda olmayan kodlar (eski/kaldırılmış kategori) seçicide görünmez ama kaydedilirken korunur (aşağıdaki `onChange`).
  const known = new Set(categories.map((category) => category.code));
  const categoryOptions = CATEGORY_KINDS.flatMap((kind) =>
    categories
      .filter((category) => category.kind === kind && category.code !== CAMPAIGN_CATEGORY)
      .map((category) => ({
        value: category.code,
        label: categoryLabel(category, uiLocale),
        group: tFilters(`group.${kind}`),
        disabled: !draft.categories.includes(category.code) && draft.categories.length >= selectableLimit
      }))
  );
  const categoryNames = draft.categories.flatMap((code) => {
    const category = categories.find((item) => item.code === code);
    return category ? [categoryLabel(category, uiLocale)] : [];
  });
  const game = games(draft.gameId || null);
  const author = authors(viewer.accountId);
  // Önizleme ertelenmiş metinle çizilir: hızlı yazarken giriş alanı önce güncellenir, önizleme boşta yetişir.
  const previewText = useDeferredValue(draft.texts[draft.defaultLocale]);

  /**
   * Formdaki ilk hatalı alan (DOM sırası): görünür alana kaydırılır ve odaklanılır. Hatalı alanlar `aria-invalid` ya da (seçici gibi
   * bileşik alanlarda) `data-invalid` ile işaretlidir; hareket azaltma tercihi varsa kaydırma animasyonsuzdur.
   */
  function focusFirstInvalid() {
    const target = formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-invalid="true"]');
    if (!target) return;
    const focusable = target.matches("input, textarea, button") ? target : target.querySelector<HTMLElement>("input, textarea, button");
    const reduce = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    target.scrollIntoView({ block: "center", behavior: reduce ? "auto" : "smooth" });
    (focusable ?? target).focus({ preventScroll: true });
  }

  // Hata metinlerindeki alt sınır sayısı: başlıkta yayın başlık alt sınırı, gövdede yayın gövde alt sınırı.
  const issueMin = (field: keyof LocaleText) => (field === "title" ? LIMITS.publishTitleMin : LIMITS.publishBodyMin);
  const textIssue = (locale: ContentLocale, field: keyof LocaleText) => issueText(issues?.texts[locale][field], { max: LIMITS[field], min: issueMin(field) });

  // Form yalnız ana dilin metnini düzenler.
  const locale = draft.defaultLocale;
  const text = draft.texts[locale];

  // Yönetim panelinde ve sade duyuruda "vazgeç" bağlantısı yoktur.
  const cancelHref = embedded || simpleAnnouncement ? null : "/community/news";
  // Alt çubuktaki durum satırı: kayıt sürerken ve bildirim varken o mesajlar ayrıca gösterildiği için boştur; aksi hâlde
  // kaydedilmiş/kaydedilmemiş bilgisi.
  const statusLine = saving ? null : notice ? null : dirty ? t("unsaved") : savedDraft ? t("draftUpToDate") : published ? t("upToDate") : t("notSavedYet");

  return (
    <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(20rem,26rem)]">
      <form
        ref={formRef}
        noValidate
        className="ltz-content-form min-w-0 overflow-hidden rounded-2xl border border-border bg-surface"
        aria-busy={saving}
        onSubmit={(event) => {
          event.preventDefault();
          void submit(false);
        }}
      >
        <div aria-hidden="true" className="h-1 bg-primary" />
        <div className="space-y-6 p-4 sm:p-6">
          {/* Tür ve durum rozetleri: resmî duyuruda tür, kayıtlı içerikte durum gösterilir (sade duyuruda gösterilmez). */}
          {!simpleAnnouncement && (draft.type === "ANNOUNCEMENT" || detail) ? (
            <div className="flex flex-wrap items-center gap-2 text-sm text-text-secondary">
              {draft.type === "ANNOUNCEMENT" ? <TypeBadge type={draft.type} /> : null}
              {detail ? <StatusBadge status={detail.status} /> : null}
            </div>
          ) : null}

          {!simpleAnnouncement ? <FormSection id="classification" title={t("sections.classification")}>
            <div className="grid gap-4 md:grid-cols-2">
              <div className="min-w-0">
                <label id={`${formId}-categories-label`} className="mb-1.5 block text-sm font-medium text-text-primary">
                  {t("categories")}
                </label>
                <div data-invalid={issues?.categories ? "true" : undefined} className={cn("rounded-xl", issues?.categories && "ring-1 ring-primary")}>
                <MultiSelect
                  id={`${formId}-categories`}
                  aria-labelledby={`${formId}-categories-label`}
                  options={categoryOptions}
                  value={draft.categories.filter((code) => known.has(code))}
                  disabled={saving}
                  placeholder={t("categoriesPlaceholder")}
                  aria-describedby={issues?.categories ? `${formId}-categories-error` : undefined}
                  onChange={(value) => update((previous) => ({ categories: [...value, ...previous.categories.filter((code) => !known.has(code))] }))}
                />
                </div>
                {issues?.categories ? <FieldError id={`${formId}-categories-error`}>{t("categoriesTooMany", { max: selectableLimit })}</FieldError> : null}
              </div>
              <div className="min-w-0">
                <GamePicker label={t("game")} value={draft.gameId} onChange={(gameId) => update({ gameId })} disabled={saving} />
              </div>
            </div>
          </FormSection> : null}

          <FormSection id="text" title={t("sections.text")}>
            <div lang={locale} className="space-y-4">
              <TextField
                id={`title-${locale}`}
                lang={locale}
                label={t("fields.title")}
                value={text.title}
                max={LIMITS.title}
                required
                disabled={saving}
                error={textIssue(locale, "title")}
                onChange={(next) => updateText(locale, "title", next)}
              />
              {!simpleAnnouncement ? <TextAreaField
                id={`summary-${locale}`}
                lang={locale}
                label={t("fields.summary")}
                value={text.summary}
                max={LIMITS.summary}
                optional
                disabled={saving}
                error={textIssue(locale, "summary")}
                onChange={(next) => updateText(locale, "summary", next)}
              /> : null}
              <NewsBodyField
                id={`body-${locale}`}
                lang={locale}
                label={simpleAnnouncement ? t("fields.announcementBody") : t("fields.body")}
                value={text.body}
                max={LIMITS.body}
                required={!hasImage}
                disabled={saving}
                placeholder={t("body.placeholder")}
                error={textIssue(locale, "body")}
                onChange={(next) => updateText(locale, "body", next)}
              />
            </div>
          </FormSection>

          <FormSection id="images" title={t("sections.images")}>
            <ImageManager
              title={text.title}
              hideRights={simpleAnnouncement}
              remote={visibleRemote}
              pending={draft.pendingImages}
              disabled={saving}
              onAdd={(added) => update((previous) => ({ pendingImages: [...previous.pendingImages, ...added] }))}
              onRemoveRemote={(imageId) => update((previous) => ({ removedImageIds: [...previous.removedImageIds, imageId] }))}
              onRemovePending={(key) =>
                update((previous) => {
                  const image = previous.pendingImages.find((item) => item.key === key);
                  if (image) releasePendingImage(image);
                  return { pendingImages: previous.pendingImages.filter((item) => item.key !== key) };
                })
              }
            />
            {draft.removedImageIds.length > 0 ? (
              <p className="flex flex-wrap items-center gap-2 text-sm text-text-secondary">
                {t("imagesRemoved", { count: draft.removedImageIds.length })}
                <button type="button" className={cn(buttonClass("ghost", "sm"), "rounded-full")} disabled={saving} onClick={() => update({ removedImageIds: [] })}>
                  {t("undoRemove")}
                </button>
              </p>
            ) : null}
          </FormSection>

          {/* Kaynaklar: yayın tarihi haber başına tek alandır (V202); kaynak adı ve bağlantı satır başına isteğe bağlıdır (V201/V202). */}
          {!simpleAnnouncement ? <FormSection id="sources" title={t("sections.sources")}>
            <div className="max-w-sm">
              <label htmlFor="source-publication-date" className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("sourceDate")} <span className="text-xs font-normal text-text-secondary">({t("optional")})</span>
              </label>
              <DatePicker
                id="source-publication-date"
                labels={dateLabels}
                value={draft.sourcePublicationDate}
                max={todayIso()}
                disabled={saving}
                invalid={issues?.sourcePublicationDate || undefined}
                describedBy={issues?.sourcePublicationDate ? "source-publication-date-error" : undefined}
                className="rounded-xl bg-background"
                onValueChange={(sourcePublicationDate) => update({ sourcePublicationDate })}
              />
              {issues?.sourcePublicationDate ? <FieldError id="source-publication-date-error">{t("sourceDateFuture")}</FieldError> : null}
            </div>
            {/* Kaynak alanları her zaman açık ve görünür; boş bırakılan satır yayımı engellemez (kaydedilmez). */}
            {draft.sources.length > 0 ? (
              <ul className="space-y-3">
                {draft.sources.map((source, index) => {
                  const issue = issues?.sources[source.key];
                  // Tek ve boş satırda "kaldır" gösterilmez; son dolu satır kaldırılınca alanlar boş bir satırla görünür kalır.
                  const removable = draft.sources.length > 1 || !isBlankSource(source);
                  return (
                    <li key={source.key}>
                      <div className="space-y-2">
                        <div className="flex min-h-9 items-center justify-between gap-3">
                          <p aria-hidden="true" className="text-xs font-semibold text-text-secondary">
                            {t("sourceLegend", { index: index + 1 })}
                          </p>
                          {removable ? (
                            <button
                              type="button"
                              className={cn(buttonClass("ghost", "sm"), "min-h-9 rounded-full text-xs")}
                              disabled={saving}
                              onClick={() =>
                                update((previous) => {
                                  const rest = previous.sources.filter((item) => item.key !== source.key);
                                  return { sources: withVisibleSource(rest) };
                                })
                              }
                            >
                              <Icon name="trash" className="size-4" />
                              {t("removeSource", { index: index + 1 })}
                            </button>
                          ) : null}
                        </div>
                        <div className="grid gap-4 md:grid-cols-2">
                          <TextField
                            id={`${source.key}-title`}
                            label={t("sourceTitle")}
                            value={source.title}
                            max={LIMITS.sourceTitle}
                            optional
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
                            optional
                            disabled={saving}
                            placeholder="https://"
                            error={issue?.url ? t(`sourceUrlIssue.${issue.url}`, { max: LIMITS.sourceUrl }) : null}
                            onChange={(url) => updateSource(source.key, { url })}
                          />
                        </div>
                      </div>
                    </li>
                  );
                })}
              </ul>
            ) : null}
            {draft.sources.length < LIMITS.sources ? (
              <button type="button" className={cn(buttonClass("secondary", "sm"), "min-h-10 rounded-full px-4")} disabled={saving} onClick={() => update((previous) => ({ sources: [...previous.sources, blankSource()] }))}>
                <Icon name="plus" className="size-4" />
                {t("addSource")}
              </button>
            ) : null}
          </FormSection> : null}

          {/* Etkinlik bağlantısı ve kampanya yalnız yöneticinin tam (sade olmayan) duyuru formunda görünür. */}
          {isAdmin && draft.type === "ANNOUNCEMENT" && !simpleAnnouncement ? (
            <FormSection id="admin" title={t("sections.admin")} hint={t("sections.adminDescription")}>
              <EventPicker value={draft.eventId} onChange={(eventId) => update({ eventId })} disabled={saving} />
              <div className="space-y-4 rounded-2xl border border-border p-4">
                <Checkbox
                  label={t("campaign.enable")}
                  hint={t("campaign.hint")}
                  checked={draft.campaign.enabled}
                  disabled={saving}
                  onChange={(event) => update((previous) => ({ campaign: { ...previous.campaign, enabled: event.target.checked } }))}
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
                        onValueChange={(startsAt) => update((previous) => ({ campaign: { ...previous.campaign, startsAt } }))}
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
                        onValueChange={(endsAt) => update((previous) => ({ campaign: { ...previous.campaign, endsAt } }))}
                      />
                      {issues?.campaign.endsAt ? <FieldError id="campaign-ends-error">{t(`campaign.${issues.campaign.endsAt}`)}</FieldError> : null}
                    </div>
                  </div>
                ) : null}
              </div>
            </FormSection>
          ) : null}
        </div>

        <div className="space-y-3 border-t border-border bg-surface-elevated/40 p-4 sm:px-6 max-lg:sticky max-lg:bottom-0 max-lg:z-10 max-lg:bg-surface">
          {!simpleAnnouncement ? <div className="min-w-0 text-xs" aria-live="polite">
            {saving ? (
              <p role="status" className="flex items-center gap-2 font-semibold text-text-primary">
                <Icon name="refresh" className="size-4 motion-safe:animate-spin" />
                {t(`steps.${step}`)}
              </p>
            ) : draftWarning ? (
              <p role="status" className="flex items-center gap-2 font-semibold text-warning">
                <Icon name="info" className="size-4" />
                {t("draftUnavailable")}
              </p>
            ) : notice ? (
              <p role="status" className="flex items-center gap-2 font-semibold text-success">
                <Icon name="check" className="size-4" />
                {notice}
              </p>
            ) : (
              <p className="text-text-secondary">{statusLine}</p>
            )}
            {failure ? <ActionError error={failure.cause} operation={failure.operation} className="mt-2" /> : null}
            {failure?.contentId && initialBaseline === null ? <p className="mt-1 text-xs text-text-secondary">{t("partialSaved")}</p> : null}
          </div> : failure ? <ActionError error={failure.cause} operation={failure.operation} className="text-xs" /> : null}
          <div className="flex flex-wrap items-center justify-end gap-2">
            {savedDraft && mode !== "edit" && !simpleAnnouncement ? (
              <button type="button" className={cn(pill("ghost"), "me-auto text-text-secondary")} disabled={saving} onClick={() => setConfirmDelete(true)}>
                <Icon name="trash" className="size-4" />
                {t("deleteDraft")}
              </button>
            ) : null}
            {cancelHref ? (
              <Link href={detail && published ? { pathname: "/community/news/[contentId]", params: { contentId: detail.id } } : cancelHref} className={pill("ghost")}>
                {t("cancel")}
              </Link>
            ) : null}
            {/* Taslak kaydı yalnız yayımlanmamış içerikte vardır (form gönderimi taslak kaydeder). */}
            {!published && !simpleAnnouncement ? (
              <button type="submit" className={pill("secondary")} disabled={saving} aria-busy={saving}>
                <Icon name="fileText" className="size-4" />
                {t("createDraft")}
              </button>
            ) : null}
            <button
              type="button"
              className={pill("primary")}
              disabled={saving || (published && !dirty)}
              aria-busy={saving}
              // Yeni haber/sade duyuru yayımlanmadan önce onay ister; resmî duyuru ve yayındaki içeriğin kaydı doğrudan gider.
              onClick={() => { if ((draft.type === "NEWS" || simpleAnnouncement) && !published) requestPublish(); else void submit(!published); }}
            >
              <Icon name={published ? "check" : "send"} className="size-4" />
              {published ? t("saveChanges") : simpleAnnouncement ? t("confirmPublishAction") : draft.type === "ANNOUNCEMENT" ? t("publishAnnouncement") : t("publish")}
            </button>
          </div>
        </div>
      </form>

      <aside aria-label={t("previewAside")} className="min-w-0 xl:sticky xl:top-24 xl:self-start">
        <ContentPreview compact={simpleAnnouncement}
          model={{
            type: draft.type,
            locale: draft.defaultLocale,
            text: previewText,
            categories: categoryNames,
            images: [
              ...visibleRemote.map((image) => ({ key: image.id, src: image.src, alt: imageAlt(image, previewText.title) })),
              ...draft.pendingImages.map((image) => ({
                key: image.key,
                src: image.url,
                alt: imageAlt({ altTr: image.altTr, altEn: image.altEn }, previewText.title)
              }))
            ],
            gameTitle: game.state === "found" ? game.value.title : null,
            authorId: viewer.accountId ?? "",
            authorName: authorLabel(author),
            avatarUrl: author.state === "found" ? author.value.avatarUrl : null
          }}
        />
      </aside>

      {confirmPublish ? (
        <ConfirmDialog
          title={t(simpleAnnouncement ? "confirmAnnouncementTitle" : "confirmPublishTitle")}
          description={simpleAnnouncement ? undefined : t("confirmPublishDescription")}
          confirmLabel={t("confirmPublishAction")}
          cancelLabel={t("cancel")}
          onConfirm={() => { setConfirmPublish(false); void submit(true); }}
          onCancel={() => setConfirmPublish(false)}
        />
      ) : null}
      {/* Yayımlama sürerken ekranı kilitleyen ilerleme katmanı (taslak kaydında çıkmaz). */}
      {saving && publishIntent && (draft.type === "NEWS" || simpleAnnouncement) ? <NewsPublishOverlay announcement={simpleAnnouncement} /> : null}

      {confirmDelete ? (
        <ConfirmDialog
          title={t("deleteDraftTitle")}
          description={t("deleteDraftDescription")}
          confirmLabel={removeDraft.pending ? t("deletingDraft") : t("deleteDraftConfirm")}
          cancelLabel={t("cancel")}
          tone="danger"
          busy={removeDraft.pending}
          onConfirm={onDeleteDraft}
          onCancel={() => {
            removeDraft.clearError();
            setConfirmDelete(false);
          }}
        >
          <ActionError error={removeDraft.error} operation="delete" className="mt-3" />
        </ConfirmDialog>
      ) : null}
    </div>
  );
}
