/** Görünürlük seviyeleri: herkes, arkadaşlar, yalnız ben. */
export const visibilities = ["PUBLIC", "FRIENDS", "PRIVATE"] as const;
/** Görünürlük seviyesi. */
export type Visibility = (typeof visibilities)[number];

/** Giriş yapmamış ziyaretçinin profilde görebileceği ayrıntı düzeyi. */
export const guestAccesses = ["BASIC", "DETAILED"] as const;
/** Ziyaretçi erişim düzeyi. */
export type GuestAccess = (typeof guestAccesses)[number];

/** Tema seçenekleri; `SYSTEM` cihazın ayarını izler. */
export const themes = ["SYSTEM", "LIGHT", "DARK"] as const;
/** Tema seçeneği. */
export type Theme = (typeof themes)[number];

/** Arayüz dilleri. */
export const locales = ["tr", "en"] as const;
/** Arayüz dili. */
export type SettingsLocale = (typeof locales)[number];

/** Gizlilik bölümleri; adlar sunucu yanıtındaki alanlarla aynıdır. */
export const privacyFields = ["friendsList", "library", "hardware", "performance"] as const;
/** Gizlilik bölümü anahtarı. */
export type PrivacyField = (typeof privacyFields)[number];

/** `GET/PUT /api/v1/user/me/privacy`: kullanıcının kendi gizlilik ayarları. */
export type PrivacySettings = {
  friendsList: Visibility;
  library: Visibility;
  hardware: Visibility;
  performance: Visibility;
  guestProfileAccess: GuestAccess;
  /** İyimser kilit; hiç kaydedilmemişse 0. */
  version: number;
};

/** `GET/PUT /api/v1/user/me/preferences`. */
export type Preferences = {
  locale: SettingsLocale;
  theme: Theme;
  /** Sunucu bu iki tercihi tutar; arayüz henüz kullanmaz, kaydederken olduğu gibi geri gönderilir. */
  reducedMotion: boolean;
  compactLayout: boolean;
  version: number;
};

/** `GET/PUT /api/v1/user/me/consents`: açık ve geri alınabilir rızalar. */
export type Consents = {
  /** Kişiselleştirilmiş öneri için favori/bitirilen oyun verisinin işlenmesi. Varsayılan: kapalı. */
  recommendation: boolean;
  recommendationChangedAt: string | null;
  version: number;
};

/**
 * `GET/PATCH /api/v1/user/me/linked-accounts`: Steam bağlantısı. Bağlama ve kaldırma Auth'tadır; burada yalnız profilde
 * gösterme izni yönetilir. Bağlı değilse `steamId` boştur ve izin değiştirilemez.
 */
export type LinkedSteam = {
  linked: boolean;
  steamId: string | null;
  showOnProfile: boolean;
  version: number;
};
