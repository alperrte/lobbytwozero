import type { LocaleText } from "../types/content.types";

/**
 * Content Service sınırları (content-service sabitleriyle birebir: `ContentTranslation`, `ContentSource`, `ContentImage`,
 * `ContentCategoryAssignment`, `ContentPublishRules`, `ContentFeedService`). İstemci doğrulaması yalnız UX içindir; asıl karar
 * sunucudadır ve sunucu yanıtı her zaman gösterilir.
 *
 * `pageSize`'tan sonraki alanlar sunucu doğrulama sınırı değil, bu özelliğin istek ve çizim ölçüleridir: toplu kart
 * okumasında kimlik sayısı (User ve Game toplu uçları), liste sayfa boyutları, seçici arama boyutları ve kartta gösterilen
 * kategori sayısı.
 */
export const LIMITS = {
  title: 150,
  summary: 500,
  body: 20_000,
  publishTitleMin: 5,
  publishBodyMin: 30,
  categories: 5,
  sources: 3,
  sourceTitle: 150,
  sourceUrl: 500,
  images: 6,
  imageBytes: 2 * 1024 * 1024,
  imageSide: 6000,
  imagePixels: 12_000_000,
  altText: 300,
  searchMin: 2,
  searchMax: 100,
  pageSize: 12,
  managedPageSize: 20,
  announcementPageSize: 5,
  commentPageSize: 50,
  batchIds: 50,
  gameSearchSize: 8,
  eventSearchSize: 10,
  cardCategories: 3
} as const;

/** Kampanya kategorisi içeriğe kendiliğinden eklenir ve içerik başına kategori sınırına sayılır; kampanyalıda seçilebilir sayı bir azalır. */
export function categoryLimit(campaignEnabled: boolean): number {
  return LIMITS.categories - (campaignEnabled ? 1 : 0);
}

export const ACCEPTED_IMAGE_TYPES = ["image/jpeg", "image/png"] as const;

/** Başlık ve kaynak adı: hiçbir kontrol karakteri (satır sonu dahil) yok. */
const TITLE_FORBIDDEN = /[\u0000-\u001f\u007f]/;
/** Özet, gövde ve yorum: satır sonu ve sekme serbest, diğer kontrol karakterleri yok. */
export const TEXT_FORBIDDEN = /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/;

export type FieldIssue = "required" | "tooLong" | "control" | "tooShortForPublish";
export type TextIssues = Partial<Record<keyof LocaleText, FieldIssue>>;

/** Sunucunun kırptığı gibi kırpılmış uzunluk (Java `strip()` ile aynı: baş/son boşluk sayılmaz). */
function strippedLength(value: string): number {
  return value.trim().length;
}

/**
 * Taslak doğrulaması: başlık zorunlu; özet ve gövde boş olabilir. `forPublish` ise sunucunun yayın kuralı da uygulanır
 * (başlık ≥ 5; gövde ≥ 30 karakter, ama en az bir geçerli görsel varsa gövde alt sınırı yoktur — `ContentPublishRules`).
 * `required` yalnız ana dil için: çeviri boş bırakılırsa hiç gönderilmez. Taslak kaydı (`forPublish: false`) bu kurala bağlı değildir.
 */
export function validateText(
  text: LocaleText,
  { forPublish, required, hasImage = false }: { forPublish: boolean; required: boolean; hasImage?: boolean }
): TextIssues {
  const issues: TextIssues = {};
  if (!required && isBlankText(text)) return issues;

  if (!text.title.trim()) issues.title = "required";
  else if (text.title.length > LIMITS.title) issues.title = "tooLong";
  else if (TITLE_FORBIDDEN.test(text.title)) issues.title = "control";
  else if (forPublish && strippedLength(text.title) < LIMITS.publishTitleMin) issues.title = "tooShortForPublish";

  if (text.summary.length > LIMITS.summary) issues.summary = "tooLong";
  else if (TEXT_FORBIDDEN.test(text.summary)) issues.summary = "control";

  if (text.body.length > LIMITS.body) issues.body = "tooLong";
  else if (TEXT_FORBIDDEN.test(text.body)) issues.body = "control";
  else if (forPublish && !hasImage && strippedLength(text.body) < LIMITS.publishBodyMin) issues.body = "tooShortForPublish";

  return issues;
}

/** Doğrulama sonucunda en az bir alan hatalıysa `true` (sonuç nesneleri yalnız hatalı alanları taşır). */
export function hasIssues(issues: object): boolean {
  return Object.keys(issues).length > 0;
}

/** Bir çeviri hiç doldurulmamışsa (üç alan da boş) gönderilmez. */
export function isBlankText(text: LocaleText): boolean {
  return !text.title.trim() && !text.summary.trim() && !text.body.trim();
}

export type SourceDraft = { key: string; title: string; url: string };
export type SourceIssue = { title?: FieldIssue; url?: "tooLong" | "invalidUrl" };

/** Hiç doldurulmamış kaynak satırı doğrulanmaz ve kaydedilmez. */
export function isBlankSource(source: Pick<SourceDraft, "title" | "url">): boolean {
  return !source.title.trim() && !source.url.trim();
}

/** Kaynak bağlantısı: yalnız `https://`, sunucu adı var, kullanıcı bilgisi ve boşluk yok (sunucudaki `requireSafeHttpsUrl`). */
export function isSafeHttpsUrl(raw: string): boolean {
  const value = raw.trim();
  if (!/^https:\/\/\S+$/.test(value)) return false;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && url.hostname !== "" && url.username === "" && url.password === "";
  } catch {
    return false;
  }
}

/** Yerel takvim günü (`yyyy-mm-dd`); kaynak tarihi gelecekte olamaz (`@PastOrPresent`). */
export function todayIso(now: Date = new Date()): string {
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/**
 * Kaynak adı ve bağlantısı ayrı ayrı isteğe bağlıdır; girilen bağlantı HTTPS olmalıdır.
 * Yayın tarihi haber alanında ayrıca doğrulanır. Tamamen boş satır kaydedilmez.
 */
export function validateSource(source: SourceDraft): SourceIssue {
  const issue: SourceIssue = {};
  if (isBlankSource(source)) return issue;
  if (source.title.length > LIMITS.sourceTitle) issue.title = "tooLong";
  else if (TITLE_FORBIDDEN.test(source.title)) issue.title = "control";
  if (source.url.trim()) {
    if (source.url.trim().length > LIMITS.sourceUrl) issue.url = "tooLong";
    else if (!isSafeHttpsUrl(source.url)) issue.url = "invalidUrl";
  }
  return issue;
}

export type CampaignIssue = { endsAt?: "required" | "past"; startsAt?: "afterEnd" };

/** Kampanya: bitiş zorunlu ve gelecekte; başlangıç isteğe bağlı ve bitişten önce (yerel `yyyy-mm-ddTHH:mm`). */
export function validateCampaign(startsAt: string, endsAt: string, now: Date = new Date()): CampaignIssue {
  const issue: CampaignIssue = {};
  const end = endsAt ? new Date(endsAt) : null;
  if (!end || Number.isNaN(end.getTime())) issue.endsAt = "required";
  else if (end.getTime() <= now.getTime()) issue.endsAt = "past";
  const start = startsAt ? new Date(startsAt) : null;
  if (end && start && !Number.isNaN(start.getTime()) && start.getTime() >= end.getTime()) issue.startsAt = "afterEnd";
  return issue;
}

/** Görsel alternatif metni: en çok `altText` karakter, kontrol karakteri yok (isteğe bağlı olduğu için boş geçerlidir). */
export function validateAltText(value: string): "tooLong" | "control" | undefined {
  if (value.length > LIMITS.altText) return "tooLong";
  if (TITLE_FORBIDDEN.test(value)) return "control";
  return undefined;
}

/** Arama metni: boş ya da 2–100 karakter, kontrol karakteri yok. */
export function searchIssue(q: string): "tooShort" | "tooLong" | "control" | undefined {
  const value = q.trim();
  if (!value) return undefined;
  if (value.length < LIMITS.searchMin) return "tooShort";
  if (value.length > LIMITS.searchMax) return "tooLong";
  if (TITLE_FORBIDDEN.test(value)) return "control";
  return undefined;
}
