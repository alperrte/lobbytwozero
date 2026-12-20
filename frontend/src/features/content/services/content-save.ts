import { isBlankSource, isBlankText, type SourceDraft } from "../schemas/content.schema";
import type { PendingImage } from "../schemas/image-validation";
import {
  CAMPAIGN_CATEGORY,
  type ContentDetail,
  type ContentLocale,
  type ContentType,
  type LocaleText
} from "../types/content.types";
import * as api from "./content-api";
import type { ContentOperation } from "./content-errors";

/** Düzenleyicinin gönderilecek hâli (formun tek kaynağı). Tarihler yerel `yyyy-mm-ddTHH:mm`. */
export type EditorDraft = {
  type: ContentType;
  defaultLocale: ContentLocale;
  texts: Record<ContentLocale, LocaleText>;
  categories: string[];
  sources: SourceDraft[];
  sourcePublicationDate: string;
  gameId: string;
  eventId: string;
  pendingImages: PendingImage[];
  removedImageIds: string[];
  campaign: { enabled: boolean; startsAt: string; endsAt: string };
};

/** Sunucudaki son hâl: detay + (varsa) ikinci dildeki metin. Karşılaştırma bu değerle yapılır. */
export type EditorBaseline = { detail: ContentDetail; translation: LocaleText | null };

/** Kaydetme sırasındaki adımlar (sunucu çağrısı sırasıyla); hata ve ilerleme metni adıma göre seçilir. */
export type SaveStep = "create" | "text" | "translation" | "categories" | "sources" | "publicationDate" | "game" | "images" | "event" | "campaign" | "publish" | "feature";

// Adımdan hata bağlamına: her adımın hatası kendi işlem türüyle çevrilir (örn. oyun adımı 422 → "oyun bağlanamadı").
const OPERATION: Record<SaveStep, ContentOperation> = {
  create: "create",
  text: "save",
  translation: "save",
  categories: "save",
  sources: "save",
  publicationDate: "save",
  game: "game",
  images: "image",
  event: "event",
  campaign: "campaign",
  publish: "publish",
  feature: "feature"
};

/** Adım hatası: hangi adımda kaldığını ve (oluşturulduysa) içerik kimliğini taşır; arayüz kimliği korur, tekrar oluşturmaz. */
export class SaveFailure extends Error {
  constructor(
    public readonly step: SaveStep,
    public readonly cause: unknown,
    public readonly contentId: string | null
  ) {
    super(`CONTENT_SAVE_FAILED:${step}`);
    this.name = "SaveFailure";
  }
  get operation(): ContentOperation {
    return OPERATION[this.step];
  }
}

/** İki dilli içerikte verilen dilin karşısındaki dil. */
export const otherLocale = (locale: ContentLocale): ContentLocale => (locale === "tr" ? "en" : "tr");

/** Yerel tarih-saat (`yyyy-mm-ddTHH:mm`) → ISO anı (UTC); boş ya da geçersizse `null`. */
export function localToIso(local: string): string | null {
  if (!local) return null;
  const date = new Date(local);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

/** ISO anını yerel `yyyy-mm-ddTHH:mm` biçimine çevirir (tarih seçici bu biçimi okur); boş ya da geçersizse boş metin. */
export function isoToLocal(iso: string | null): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** Detaydaki ana dil metni, düzenlenebilir biçimde (boş özet ve gövde boş metin olur). */
export const textOf = (detail: ContentDetail): LocaleText => ({ title: detail.title, summary: detail.summary ?? "", body: detail.body ?? "" });
// Karşılaştırmalar kenar boşluklarını yok sayar (sunucu da kırpar); "değişti mi" kararı yalnız gerçek farka bakar.
const sameText = (left: LocaleText, right: LocaleText) =>
  left.title.trim() === right.title.trim() && left.summary.trim() === right.summary.trim() && left.body.trim() === right.body.trim();
const sameList = (left: readonly string[], right: readonly string[]) =>
  left.length === right.length && [...left].sort().join("|") === [...right].sort().join("|");

/** Değişen alanlar (PATCH yalnız bunları taşır; boş özet/gövde alanı temizler). */
export function textChange(before: LocaleText, after: LocaleText): Partial<LocaleText> {
  const change: Partial<LocaleText> = {};
  if (before.title.trim() !== after.title.trim()) change.title = after.title.trim();
  if (before.summary.trim() !== after.summary.trim()) change.summary = after.summary;
  if (before.body.trim() !== after.body.trim()) change.body = after.body;
  return change;
}

/** Gönderilecek kaynaklar: tamamen boş satırlar atlanır; boş bağlantı `null` olur (bağlantı isteğe bağlı, V201). */
function normalizedSources(sources: readonly SourceDraft[]) {
  return sources
    .filter((source) => !isBlankSource(source))
    .map((source) => ({ title: source.title.trim() || null, url: source.url.trim() || null, date: null }));
}

/** Kaynak listesi sunucudakinden farklı mı (yalnız ad ve bağlantı karşılaştırılır; tarih artık haber alanındadır). */
function sourcesChanged(baseline: ContentDetail | null, sources: readonly SourceDraft[]): boolean {
  const next = normalizedSources(sources);
  const previous = baseline?.sources ?? [];
  return JSON.stringify(next.map(({ title, url }) => ({ title, url }))) !== JSON.stringify(previous.map((source) => ({ title: source.title, url: source.url })));
}

/** Kampanya sunucudakinden farklı mı: kapatıldı, yeni açıldı ya da başlangıç/bitiş anı değişti. */
function campaignChanged(baseline: ContentDetail | null, draft: EditorDraft): boolean {
  const before = baseline?.campaign ?? null;
  if (!draft.campaign.enabled) return before !== null;
  if (!before) return true;
  return localToIso(draft.campaign.endsAt) !== new Date(before.endsAt).toISOString()
    || (localToIso(draft.campaign.startsAt) ?? null) !== (before.startsAt ? new Date(before.startsAt).toISOString() : null);
}

/** Kaydedilmemiş değişiklik var mı (sayfadan ayrılma uyarısı ve "kaydedildi" durumu için). */
export function isDirty(draft: EditorDraft, baseline: EditorBaseline | null): boolean {
  if (!baseline) return !isBlankText(draft.texts[draft.defaultLocale]) || draft.pendingImages.length > 0;
  const detail = baseline.detail;
  const second = otherLocale(draft.defaultLocale);
  return (
    !sameText(textOf(detail), draft.texts[draft.defaultLocale]) ||
    !sameText(baseline.translation ?? { title: "", summary: "", body: "" }, draft.texts[second]) ||
    !sameList(detail.categories.filter((code) => code !== CAMPAIGN_CATEGORY), draft.categories) ||
    sourcesChanged(detail, draft.sources) ||
    (detail.sourcePublicationDate ?? "") !== draft.sourcePublicationDate ||
    (detail.gameId ?? "") !== draft.gameId ||
    (detail.eventId ?? "") !== draft.eventId ||
    draft.pendingImages.length > 0 ||
    draft.removedImageIds.length > 0 ||
    campaignChanged(detail, draft)
  );
}

type SaveOptions = {
  isAdmin: boolean;
  publish: boolean;
  /** Yayından hemen sonra öne çıkar (yalnız yönetici; editörde şu an hiç istenmez). */
  featureAfterPublish: boolean;
  /** Her adım başlarken çağrılır: arayüz "şu adım kaydediliyor" durumunu gösterir. */
  onStep?: (step: SaveStep) => void;
  /** Her görsel yüklendiğinde (ya da silindiğinde) çağrılır: arayüz bekleyen listeden düşer, tekrar yüklenmez. */
  onImageDone?: (change: { uploadedKey?: string; deletedId?: string }) => void;
};

/**
 * Taslağı sunucuya yazar. Sıra sözleşmeden gelir: önce taslak (yoksa oluşturulur), sonra ana dil metni, çeviri, kampanya
 * kaldırma, kategoriler (kampanya kategorisi 5 sınırına sayılır), kaynaklar, oyun, görseller, etkinlik, kampanya; en son
 * istenirse yayın ve öne çıkarma. Her adım yalnız değişiklik varsa çağrılır; hata `SaveFailure` olarak yükselir.
 */
export async function saveContent(draft: EditorDraft, baseline: EditorBaseline | null, options: SaveOptions): Promise<string> {
  const detail = baseline?.detail ?? null;
  let contentId = detail?.id ?? null;

  // Her sunucu çağrısı adımla sarılır: hata hangi adımda olduğunu ve (oluşturulduysa) içerik kimliğini taşır.
  async function step<T>(name: SaveStep, run: () => Promise<T>): Promise<T> {
    options.onStep?.(name);
    try {
      return await run();
    } catch (error) {
      throw new SaveFailure(name, error, contentId);
    }
  }

  const primary = draft.texts[draft.defaultLocale];
  if (!contentId) {
    // Yeni içerik: taslak ilk çağrıda oluşur, kalan alanlar ardından ayrı uçlarla yazılır.
    const created = await step("create", () => api.createDraft({ type: draft.type, locale: draft.defaultLocale, text: primary }));
    contentId = created.id;
  } else if (detail) {
    // Var olan içerik: yalnız değişen metin alanları gönderilir.
    const change = textChange(textOf(detail), primary);
    if (Object.keys(change).length > 0) await step("text", () => api.updateText(contentId!, change));
  }
  const id = contentId;

  // İkinci dil: boşaltıldıysa çeviri silinir, doldurulduysa ve değiştiyse yazılır; boş ve zaten yoksa hiçbir şey yapılmaz.
  const second = otherLocale(draft.defaultLocale);
  const translation = draft.texts[second];
  const hadTranslation = baseline?.translation != null;
  if (isBlankText(translation)) {
    if (hadTranslation) await step("translation", () => api.deleteTranslation(id, second));
  } else if (!hadTranslation || !sameText(baseline!.translation!, translation)) {
    await step("translation", () => api.putTranslation(id, second, translation));
  }

  // Kampanya kapatılıyorsa kategorilerden ÖNCE kaldırılır: kampanya kategorisi 5 kategori sınırına sayıldığı için sıra önemlidir.
  const hadCampaign = detail?.campaign != null;
  if (options.isAdmin && !draft.campaign.enabled && hadCampaign) {
    await step("campaign", () => api.removeCampaign(id));
  }

  // Kampanya kategorisi kampanya ucundan yönetilir; karşılaştırmada ve gönderimde dışarıda tutulur.
  const currentCategories = (detail?.categories ?? []).filter((code) => code !== CAMPAIGN_CATEGORY);
  if (!sameList(currentCategories, draft.categories)) {
    await step("categories", () => api.replaceCategories(id, draft.categories));
  }

  if (sourcesChanged(detail, draft.sources)) {
    await step("sources", () => api.replaceSources(id, normalizedSources(draft.sources)));
  }

  if ((detail?.sourcePublicationDate ?? "") !== draft.sourcePublicationDate) {
    await step("publicationDate", () => api.replacePublicationDate(id, draft.sourcePublicationDate || null));
  }

  if ((detail?.gameId ?? "") !== draft.gameId) {
    await step("game", () => (draft.gameId ? api.linkGame(id, draft.gameId) : api.unlinkGame(id)));
  }

  // Görseller sırayla işlenir ve her biri bitince arayüze haber verilir; hata olursa tamamlananlar yeniden yüklenmez.
  for (const imageId of draft.removedImageIds) {
    await step("images", () => api.deleteImage(id, imageId));
    options.onImageDone?.({ deletedId: imageId });
  }
  for (const image of draft.pendingImages) {
    await step("images", () =>
      api.uploadImage(id, image.file, { altTr: image.altTr.trim() || undefined, altEn: image.altEn.trim() || undefined })
    );
    options.onImageDone?.({ uploadedKey: image.key });
  }

  // Etkinlik bağlantısı ve kampanya yalnız yöneticinin resmî duyurusunda (kampanya: yönetici, etkin ve değişmişse) yazılır.
  if (options.isAdmin && draft.type === "ANNOUNCEMENT" && (detail?.eventId ?? "") !== draft.eventId) {
    await step("event", () => (draft.eventId ? api.linkEvent(id, draft.eventId) : api.unlinkEvent(id)));
  }

  if (options.isAdmin && draft.campaign.enabled && campaignChanged(detail, draft)) {
    const endsAt = localToIso(draft.campaign.endsAt);
    if (endsAt) await step("campaign", () => api.scheduleCampaign(id, localToIso(draft.campaign.startsAt), endsAt));
  }

  // Yayın en sona kalır: önceki adımlardan biri başarısız olursa içerik yarım hâlde yayımlanmaz.
  if (options.publish && detail?.status !== "PUBLISHED") {
    await step("publish", () => api.publishContent(id));
    if (options.isAdmin && options.featureAfterPublish) await step("feature", () => api.featureContent(id));
  }

  return id;
}

/** Düzenleme için sunucu hâli: ana dil detayı ve (varsa) ikinci dildeki metin; kaydetme bu değerle kıyaslanır. */
export async function loadBaseline(contentId: string, signal?: AbortSignal): Promise<EditorBaseline> {
  return baselineFrom(await api.fetchContent(contentId, null, signal), signal, false);
}

/**
 * Elde olan ana dil detayından editör başlangıcı: yalnız çeviri varsa ikinci dil okunur (son taslak açılışında detay
 * yeniden istenmez). Detay ana dilde değilse güvenli yol olarak yeniden okunur.
 */
export async function baselineFrom(detail: ContentDetail, signal?: AbortSignal, refetchIfTranslated = true): Promise<EditorBaseline> {
  // `availableLocales[0]` içeriğin ana dilidir (bkz. ContentDetail).
  const primaryLocale = detail.availableLocales[0] ?? detail.locale;
  if (refetchIfTranslated && detail.locale !== primaryLocale) return loadBaseline(detail.id, signal);
  const contentId = detail.id;
  const second = detail.availableLocales.find((locale) => locale !== primaryLocale);
  if (!second) return { detail, translation: null };
  const translated = await api.fetchContent(contentId, second, signal);
  return { detail, translation: translated.locale === second ? textOf(translated) : null };
}
