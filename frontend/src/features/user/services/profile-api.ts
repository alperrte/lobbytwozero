import { apiUrl } from "@/shared/lib/api/client";
import {
  playerTypes,
  type ImageKind,
  type MyProfile,
  type MyProfileUpdate,
  type CountSection,
  type PlayerType,
  type ProfileImage,
  type ProfileStats,
  type SectionStatus,
  type SteamLink
} from "../types/profile.types";
import type { PlayerCard } from "../types/activity.types";
import { userRequest } from "./user-http";

/** User medya uçlarının yol öneki; yalnız bu önekle başlayan görsel yolu kabul edilir. */
const MEDIA_PREFIX = "/api/v1/user/media/";

/** Boş olmayan metin; değilse `null`. */
function text(value: unknown): string | null {
  return typeof value === "string" && value.trim() !== "" ? value : null;
}

/** User medya yolu ise döner (`..` içeren yol reddedilir); değilse `null`. */
function mediaPath(value: unknown): `/${string}` | null {
  return typeof value === "string" && value.startsWith(MEDIA_PREFIX) && !value.includes("..")
    ? (value as `/${string}`)
    : null;
}

/** Yalnız User medya yolunu kabul eder; başka yol ya da dış adres yok sayılır. */
function image(value: unknown): ProfileImage | null {
  const record = typeof value === "object" && value !== null ? (value as Record<string, unknown>) : {};
  const small = mediaPath(record.small);
  const large = mediaPath(record.large) ?? small;
  return small && large ? { small: apiUrl(small), large: apiUrl(large) } : null;
}

/** Başka okuyucuların (açık profil) aynı görsel doğrulamasını kullanması için. */
export const toProfileImage = image;

/** Okunabilir bir tarih dizesini aynen döner; aksi halde `null`. */
function isoDate(value: unknown): string | null {
  return typeof value === "string" && !Number.isNaN(Date.parse(value)) ? value : null;
}

/** Dizideki metin öğeleri; dizi değilse boş dizi. */
function strings(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((item): item is string => typeof item === "string") : [];
}

/** Başka okuyucuların (açık profil) aynı liste okumasını kullanması için. */
export const toStringList = strings;

/** Oyuncu tipi listesini yalnız bilinen değerlere süzer. */
export function toPlayerTypes(value: unknown): PlayerType[] {
  return strings(value).filter((item): item is PlayerType => (playerTypes as readonly string[]).includes(item));
}

/** Gövdeyi savunmacı okur; bilinmeyen alanlar yok sayılır. */
export function toMyProfile(body: unknown): MyProfile {
  const r = typeof body === "object" && body !== null ? (body as Record<string, unknown>) : {};
  return {
    username: text(r.username),
    displayName: text(r.displayName),
    bio: text(r.bio),
    country: text(r.country),
    playerTypes: toPlayerTypes(r.playerTypes),
    favoriteGenres: strings(r.favoriteGenres),
    favoritePlatforms: strings(r.favoritePlatforms),
    avatar: image(r.avatar),
    cover: image(r.cover),
    memberSince: isoDate(r.memberSince),
    version: typeof r.version === "number" ? r.version : 0
  };
}

/** Kendi profilini getirir. */
export async function getMyProfile(signal?: AbortSignal): Promise<MyProfile> {
  return toMyProfile(await userRequest<unknown>("/api/v1/user/me", { signal }));
}

/** Profili günceller; yalnız gönderilen alanlar değişir. Sürüm uyuşmazsa sunucu 409 döner. */
export async function updateMyProfile(update: MyProfileUpdate, signal?: AbortSignal): Promise<MyProfile> {
  return toMyProfile(
    await userRequest<unknown>("/api/v1/user/me/profile", { method: "PATCH", json: update, signal })
  );
}

/** Avatar ya da kapak görselini ham gövdeyle yükler ve güncel profili döner. */
export async function uploadMyImage(kind: ImageKind, file: File, signal?: AbortSignal): Promise<MyProfile> {
  return toMyProfile(
    await userRequest<unknown>(`/api/v1/user/me/${kind}`, {
      method: "PUT",
      raw: { data: file, type: file.type },
      signal
    })
  );
}

/** Avatar ya da kapak görselini kaldırır. */
export async function removeMyImage(kind: ImageKind, signal?: AbortSignal): Promise<void> {
  await userRequest<void>(`/api/v1/user/me/${kind}`, { method: "DELETE", signal });
}

/** Toplu kart ucunun istek başına kabul ettiği en fazla kimlik sayısı. */
const PROFILE_CARDS_BATCH_LIMIT = 50;

/** Kullanıcı kimliği (UUID) biçimi; uymayan kimlik toplu isteğe eklenmez. */
const USER_ID = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

/** Özetin bir bölümünü okur; sayı yalnız `AVAILABLE` iken ve geçerliyse doludur. */
function section(value: unknown, countKey: string): CountSection {
  const r = typeof value === "object" && value !== null ? (value as Record<string, unknown>) : {};
  const status: SectionStatus =
    r.status === "AVAILABLE" || r.status === "HIDDEN" ? r.status : "UNAVAILABLE";
  const count = r[countKey];
  return { status, count: status === "AVAILABLE" && typeof count === "number" && count >= 0 ? count : null };
}

/** Yanıttaki `summary` bloğunu okur; eksik ya da tanınmayan bölüm "henüz yok" sayılır. */
export function toProfileStats(body: unknown): ProfileStats {
  const root = typeof body === "object" && body !== null ? (body as Record<string, unknown>) : {};
  const summary =
    typeof root.summary === "object" && root.summary !== null ? (root.summary as Record<string, unknown>) : {};
  return {
    friends: section(summary.friends, "count"),
    library: section(summary.library, "collection"),
    reviews: section(summary.reviews, "count")
  };
}

/** Kendi profilinin sayı özeti (`GET /profiles/{userId}`). Kimlik UUID değilse istek atılmaz. */
export async function getProfileStats(userId: string, signal?: AbortSignal): Promise<ProfileStats> {
  if (!USER_ID.test(userId)) {
    throw new TypeError("userId UUID olmalı");
  }
  return toProfileStats(await userRequest<unknown>(`/api/v1/user/profiles/${userId}`, { signal }));
}

/** Bağlı hesaplar listesinden yalnız Steam durumunu çıkarır. */
export async function getSteamLink(signal?: AbortSignal): Promise<SteamLink> {
  const body = await userRequest<unknown>("/api/v1/user/me/linked-accounts", { signal });
  const accounts =
    typeof body === "object" && body !== null && Array.isArray((body as { accounts?: unknown }).accounts)
      ? ((body as { accounts: unknown[] }).accounts as Record<string, unknown>[])
      : [];
  const steam = accounts.find((account) => account?.provider === "STEAM");
  return { linked: steam?.linked === true, showOnProfile: steam?.showOnProfile === true };
}

/** Kart listesi gövdesini (`items`) okur; toplu kart ve arama aynı biçimi döner. Geçersiz kimlikli satırlar atlanır. */
export function toPlayerCards(body: unknown): PlayerCard[] {
  const items = typeof body === "object" && body !== null && Array.isArray((body as { items?: unknown }).items)
    ? ((body as { items: unknown[] }).items as Record<string, unknown>[])
    : [];
  return items.flatMap((item) =>
    typeof item?.userId === "string" && USER_ID.test(item.userId)
      ? [
          {
            userId: item.userId,
            username: text(item.username),
            displayName: text(item.displayName),
            avatar: image(item.avatar)?.small ?? null
          }
        ]
      : []
  );
}

/**
 * Oyuncu kartları (`POST /profiles/batch`, en çok 50 kimlik). İstek sırası korunur; olmayan, devre dışı ya da engel ilişkisi
 * olan hesaplar sunucuda sessizce atlanır, bu yüzden dönen liste girdiden kısa olabilir.
 */
export async function getProfileCards(userIds: readonly string[], signal?: AbortSignal): Promise<PlayerCard[]> {
  const ids = [...new Set(userIds)].filter((id) => USER_ID.test(id)).slice(0, PROFILE_CARDS_BATCH_LIMIT);
  if (ids.length === 0) {
    return [];
  }
  return toPlayerCards(
    await userRequest<unknown>("/api/v1/user/profiles/batch", { method: "POST", json: { userIds: ids }, signal })
  );
}
