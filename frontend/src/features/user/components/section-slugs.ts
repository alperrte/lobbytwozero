/**
 * Hesap ayarları ve profil düzenleme bölümlerinin adres çapaları (`#gizlilik`, `#age` …). Türkçe sayfada Türkçe, İngilizce
 * sayfada İngilizce ad kullanılır. Türkçe adlar ASCII'dir: "yaş" adres çubuğunda `%C5%9F` gibi okunmaz bir biçime döner.
 */
const TURKISH_SLUGS = {
  privacy: "gizlilik",
  consents: "rizalar",
  preferences: "tercihler",
  steam: "steam",
  security: "guvenlik",
  "link-accounts": "hesap-bagla",
  age: "yas",
  deletion: "silme",
  images: "gorseller",
  info: "bilgiler",
  prefs: "oyun-tercihleri"
} as const;

/** Bölüm anahtarı; İngilizce çapa adıyla aynıdır. */
export type SectionKey = keyof typeof TURKISH_SLUGS;

/** Tüm bölüm anahtarları (adresteki çapayı çözmek için). */
const KEYS = Object.keys(TURKISH_SLUGS) as SectionKey[];

/** Bölümün bu dildeki çapa adı (başında `#` yok). */
export function sectionSlug(key: SectionKey, locale: string): string {
  return locale === "tr" ? TURKISH_SLUGS[key] : key;
}

/**
 * Adresteki çapanın bölüm anahtarı. İki dildeki ad da tanınır: dil değiştiren ya da eski bir bağlantıyı açan kullanıcı yine
 * doğru bölüme gider. Tanınmayan çapa için `null`.
 */
export function sectionFromHash(hash: string): SectionKey | null {
  const value = hash.startsWith("#") ? hash.slice(1) : hash;
  return KEYS.find((key) => key === value || TURKISH_SLUGS[key] === value) ?? null;
}
