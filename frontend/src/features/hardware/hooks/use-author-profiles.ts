"use client";

import { useMemo } from "react";
import { getProfileCards } from "@/features/user/services/profile-api";
import { useHardwareQuery } from "./use-hardware-query";

/** Yazarın gösterilebilen kartı. Yalnız User toplu kartının (`POST /user/profiles/batch`) ad, kullanıcı adı ve avatarı. */
export type AuthorProfile = { userId: string; displayName: string | null; username: string | null; avatarUrl: string | null };

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
/** User toplu kart ucunun istek başına kimlik sınırı. */
const BATCH_LIMIT = 50;

/** Geçerli UUID'leri küçük harfe çevirir, tekilleştirir ve sıralar; aynı küme her zaman aynı anahtarı üretir. */
function normalize(authorIds: readonly (string | null | undefined)[]): string[] {
  const unique = new Set<string>();
  for (const value of authorIds) if (typeof value === "string" && UUID.test(value)) unique.add(value.toLowerCase());
  return [...unique].sort();
}

async function loadProfiles(ids: readonly string[], signal: AbortSignal): Promise<AuthorProfile[]> {
  const chunks: string[][] = [];
  for (let index = 0; index < ids.length; index += BATCH_LIMIT) chunks.push(ids.slice(index, index + BATCH_LIMIT));
  const settled = await Promise.allSettled(chunks.map((chunk) => getProfileCards(chunk, signal)));
  // Durdurma hatası çağırana gider (sorgu bunu yok sayar). Başka hatalar yalnız o grubun yazarlarını "erişilemeyen" bırakır.
  if (signal.aborted) throw new DOMException("Aborted", "AbortError");
  const cards = settled.flatMap((result) => (result.status === "fulfilled" ? result.value : []));
  if (cards.length === 0 && settled.some((result) => result.status === "rejected")) {
    const failure = settled.find((result): result is PromiseRejectedResult => result.status === "rejected");
    throw failure?.reason;
  }
  return cards.map((card) => ({ userId: card.userId, displayName: card.displayName, username: card.username, avatarUrl: card.avatar }));
}

/**
 * Bir sayfadaki yazarların ad/avatar kartlarını TEK toplu istekle çözer (kimlikler tekilleştirilir; 50'den fazlaysa 50'şerlik
 * gruplar). Dönen harita anahtarı küçük harfli kullanıcı kimliğidir. Yanıtta olmayan kimlik (gizli, engelli, silinmiş,
 * yasaklı, bulunamadı) ya da istek hatası için haritada GİRİŞ YOKTUR: arayüz yalnız nötr "Silinmiş veya erişilemeyen
 * kullanıcı" gösterir, profil bağlantısı ve kimlik metni vermez. `resolved` yanıt ya da hata netleşince (kimlik yoksa hemen)
 * true olur; o zamana kadar arayüz iskelet çizer, böylece yanlış "erişilemeyen" parlaması olmaz.
 */
export function useAuthorProfiles(authorIds: readonly (string | null | undefined)[]) {
  const key = normalize(authorIds).join(",");
  const ids = useMemo(() => (key ? key.split(",") : []), [key]);
  const query = useHardwareQuery(`authors:${key}`, (signal) => loadProfiles(ids, signal), ids.length > 0);
  const profiles = useMemo(() => new Map<string, AuthorProfile>((query.data ?? []).map((card) => [card.userId.toLowerCase(), card])), [query.data]);
  const resolved = ids.length === 0 || query.data !== undefined || query.error !== undefined;
  return { profiles: profiles as ReadonlyMap<string, AuthorProfile>, resolved };
}
