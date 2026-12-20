"use client";

import { useSyncExternalStore } from "react";
import { followForum, unfollowForum } from "../services/community-api";
import type { Forum, ForumFollowState } from "../types/community.types";
import { useAction } from "./use-action";

/** Bir forumun bu sayfada bilinen takip durumu ve takipçi sayısı. */
type Entry = { following: boolean; followerCount: number };

/**
 * Forum takip durumunun sayfa genelinde paylaşılan bellek içi kaydı. Sunucu yanıtı (takip/takibi bırakma) buraya yazılır;
 * panel, forum sayfası ve akış aynı forumu aynı durumla gösterir. Forum listesi yeniden istenmez, yalnız değişen forumun
 * durumu ve takipçi sayısı güncellenir. Sayaç yalnız sunucu yanıtıyla değişir (iyimser güncelleme yok).
 */
const overrides = new Map<string, Entry>();
const listeners = new Set<() => void>();
let version = 0;

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

const getVersion = () => version;

/** Sunucunun takip/bırakma yanıtını kayda yazar ve abone olan bileşenleri günceller. */
function recordFollow(state: ForumFollowState) {
  overrides.set(state.forumId, { following: state.following, followerCount: state.followerCount });
  version += 1;
  listeners.forEach((listener) => listener());
}

/** Test yardımcı: kaydı temizler (aboneleri bilgilendirmez). */
export function resetFollowRecords() {
  overrides.clear();
  version += 1;
}

/**
 * Sunucunun forum görünümüyle bu sayfada yapılmış takip değişikliklerini birleştirir. Dönen işlev, forum için önce yerel
 * kaydı (varsa), yoksa sunucu alanlarını (`followedByMe`, `followerCount`) okur; misafirde `followedByMe` yoktur, takip edilmiyor sayılır.
 */
export function useFollowLookup() {
  useSyncExternalStore(subscribe, getVersion, getVersion);
  return (forum: Pick<Forum, "id" | "followedByMe" | "followerCount">): Entry =>
    overrides.get(forum.id) ?? { following: forum.followedByMe === true, followerCount: forum.followerCount ?? 0 };
}

/**
 * Takip et / bırak eylemi (tek uçuşlu; `follow` true ise takip eder). Çağrı `features/community/services` içindeki
 * `followForum` / `unfollowForum` ile yapılır; başarıda kayıt güncellenir ve `onChanged` çağrılır, hata çağırana kalır.
 * Giriş gerekliliği sunucuda denetlenir; misafir için arayüz eylemi göstermez/girişe yönlendirir.
 */
export function useFollowAction(onChanged?: (state: ForumFollowState) => void) {
  return useAction(async (forumId: string, follow: boolean) => {
    const state = await (follow ? followForum(forumId) : unfollowForum(forumId));
    recordFollow(state);
    onChanged?.(state);
    return state;
  });
}
