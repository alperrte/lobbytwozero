import {
  guestAccesses,
  locales,
  themes,
  visibilities,
  type Consents,
  type GuestAccess,
  type LinkedSteam,
  type Preferences,
  type PrivacySettings,
  type SettingsLocale,
  type Theme,
  type Visibility
} from "../types/settings.types";
import { userRequest } from "./user-http";

/** Gizlilik ayarları ucu. */
const PRIVACY_PATH = "/api/v1/user/me/privacy";
/** Dil, tema ve görünüm tercihleri ucu. */
const PREFERENCES_PATH = "/api/v1/user/me/preferences";
/** İzin (rıza) ayarları ucu. */
const CONSENTS_PATH = "/api/v1/user/me/consents";
/** Bağlı dış hesaplar ucu. */
const LINKED_PATH = "/api/v1/user/me/linked-accounts";

/** Steam kimliği (SteamID64): 17 haneli sayı. */
const STEAM_ID = /^\d{17}$/;

/** Nesne ise kayıt olarak döner; değilse boş kayıt. */
function record(body: unknown): Record<string, unknown> {
  return typeof body === "object" && body !== null ? (body as Record<string, unknown>) : {};
}

/** Değer izin verilen listede ise döner; değilse `fallback`. */
function pick<T extends string>(allowed: readonly T[], value: unknown, fallback: T): T {
  return typeof value === "string" && (allowed as readonly string[]).includes(value) ? (value as T) : fallback;
}

/** Negatif olmayan tam sayı sürüm; değilse 0. */
function version(value: unknown): number {
  return typeof value === "number" && Number.isInteger(value) && value >= 0 ? value : 0;
}

/**
 * Gövdeyi savunmacı okur. Tanınmayan görünürlük değeri en kısıtlayıcı seçeneğe (`PRIVATE`/`BASIC`) çekilir:
 * bilinmeyen bir değeri daha açık göstermek kullanıcıya yanlış güven verir.
 */
export function toPrivacySettings(body: unknown): PrivacySettings {
  const r = record(body);
  return {
    friendsList: pick<Visibility>(visibilities, r.friendsList, "PRIVATE"),
    library: pick<Visibility>(visibilities, r.library, "PRIVATE"),
    hardware: pick<Visibility>(visibilities, r.hardware, "PRIVATE"),
    performance: pick<Visibility>(visibilities, r.performance, "PRIVATE"),
    guestProfileAccess: pick<GuestAccess>(guestAccesses, r.guestProfileAccess, "BASIC"),
    version: version(r.version)
  };
}

/** Tercih yanıtını savunmacı okur; tanınmayan dil ve tema varsayılana (`tr`, `SYSTEM`) döner. */
export function toPreferences(body: unknown): Preferences {
  const r = record(body);
  return {
    locale: pick<SettingsLocale>(locales, r.locale, "tr"),
    theme: pick<Theme>(themes, r.theme, "SYSTEM"),
    reducedMotion: r.reducedMotion === true,
    compactLayout: r.compactLayout === true,
    version: version(r.version)
  };
}

/** Rıza yalnız açıkça `true` ise verilmiş sayılır; eksik ya da bozuk alan "rıza yok" demektir. */
export function toConsents(body: unknown): Consents {
  const r = record(body);
  const changedAt = r.recommendationChangedAt;
  return {
    recommendation: r.recommendation === true,
    recommendationChangedAt:
      typeof changedAt === "string" && !Number.isNaN(Date.parse(changedAt)) ? changedAt : null,
    version: version(r.version)
  };
}

/** Kendi gizlilik ayarlarını getirir. */
export async function getPrivacy(signal?: AbortSignal): Promise<PrivacySettings> {
  return toPrivacySettings(await userRequest<unknown>(PRIVACY_PATH, { signal }));
}

/** Gizlilik ayarlarının tamamını yazar (`version` son görülen sürüm olmalı; uyuşmazsa 409). */
export async function savePrivacy(settings: PrivacySettings, signal?: AbortSignal): Promise<PrivacySettings> {
  return toPrivacySettings(await userRequest<unknown>(PRIVACY_PATH, { method: "PUT", json: settings, signal }));
}

/** Kendi tercihlerini getirir. */
export async function getPreferences(signal?: AbortSignal): Promise<Preferences> {
  return toPreferences(await userRequest<unknown>(PREFERENCES_PATH, { signal }));
}

/** Tercihleri kaydeder (`version` son görülen sürüm olmalı; uyuşmazsa 409). */
export async function savePreferences(preferences: Preferences, signal?: AbortSignal): Promise<Preferences> {
  return toPreferences(
    await userRequest<unknown>(PREFERENCES_PATH, { method: "PUT", json: preferences, signal })
  );
}

/** Kendi izin ayarlarını getirir. */
export async function getConsents(signal?: AbortSignal): Promise<Consents> {
  return toConsents(await userRequest<unknown>(CONSENTS_PATH, { signal }));
}

/** Rızaların tamamını yazar; yalnız `version` ve `recommendation` gönderilir. */
export async function saveConsents(consents: Consents, signal?: AbortSignal): Promise<Consents> {
  return toConsents(
    await userRequest<unknown>(CONSENTS_PATH, {
      method: "PUT",
      json: { version: consents.version, recommendation: consents.recommendation },
      signal
    })
  );
}

/** Tek bir bağlı hesap kaydını Steam bağlantı durumuna çevirir. */
function toSteamRecord(value: unknown): LinkedSteam {
  const r = record(value);
  const steamId = typeof r.externalId === "string" && STEAM_ID.test(r.externalId) ? r.externalId : null;
  // Bağlı sayılmak için kimlik de geçerli olmalı; bozuk kayıt "bağlı değil" gibi davranır, izin açılamaz.
  const linked = r.linked === true && steamId !== null;
  return { linked, steamId: linked ? steamId : null, showOnProfile: linked && r.showOnProfile === true, version: version(r.version) };
}

/** Bağlı hesaplar listesinden Steam kaydını çıkarır; kayıt yoksa bağlı değil sayılır. */
export function toLinkedSteam(body: unknown): LinkedSteam {
  const accounts = Array.isArray(record(body).accounts) ? (record(body).accounts as unknown[]) : [];
  const steam = accounts.find((account) => record(account).provider === "STEAM");
  return toSteamRecord(steam);
}

/** Steam bağlantı durumunu getirir. */
export async function getLinkedSteam(signal?: AbortSignal): Promise<LinkedSteam> {
  return toLinkedSteam(await userRequest<unknown>(LINKED_PATH, { signal }));
}

/** Steam bağlantısının profilde gösterilme iznini yazar (`version` son görülen sürüm olmalı; uyuşmazsa 409). */
export async function saveSteamVisibility(
  steam: LinkedSteam,
  showOnProfile: boolean,
  signal?: AbortSignal
): Promise<LinkedSteam> {
  return toSteamRecord(
    await userRequest<unknown>(`${LINKED_PATH}/steam`, {
      method: "PATCH",
      json: { version: steam.version, showOnProfile },
      signal
    })
  );
}
