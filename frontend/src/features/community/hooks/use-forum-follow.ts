"use client";

import { useSyncExternalStore } from "react";
import { followForum, unfollowForum } from "../services/community-api";
import type { Forum, ForumFollowState } from "../types/community.types";
import { useAction } from "./use-action";

/**
 * Forum takip durumunun sayfa genelinde paylaşılan bellek içi kaydı. Sunucu yanıtı (takip/takibi bırakma) buraya yazılır;
 * panel, forum sayfası ve akış aynı forumu aynı durumla gösterir. Forum listesi yeniden istenmez, yalnız değişen forumun
 * durumu ve takipçi sayısı güncellenir. Sayaç yalnız sunucu yanıtıyla değişir (iyimser güncelleme yok).
 */
type Entry = { following: boolean; followerCount: number };

const overrides = new Map<string, Entry>();
const listeners = new Set<() => void>();
let version = 0;

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

const getVersion = () => version;

export function recordFollow(state: ForumFollowState) {
  overrides.set(state.forumId, { following: state.following, followerCount: state.followerCount });
  version += 1;
  listeners.forEach((listener) => listener());
}

/** Test yardımcı: kaydı temizler. */
export function resetFollowRecords() {
  overrides.clear();
  version += 1;
}

/** Sunucunun forum görünümüyle bu sayfada yapılmış takip değişikliklerini birleştirir. */
export function useFollowLookup() {
  useSyncExternalStore(subscribe, getVersion, getVersion);
  return (forum: Pick<Forum, "id" | "followedByMe" | "followerCount">): Entry =>
    overrides.get(forum.id) ?? { following: forum.followedByMe === true, followerCount: forum.followerCount ?? 0 };
}

/** Bu sayfada takip durumu değişen forumların kümesi (panel listelerini yeniden istemeden yerleştirmek için). */
export function useFollowChanges(): ReadonlyMap<string, Entry> {
  useSyncExternalStore(subscribe, getVersion, getVersion);
  return overrides;
}

/** Takip et / bırak eylemi (tek uçuşlu). Başarıda kayıt güncellenir; hata çağırana kalır. */
export function useFollowAction(onChanged?: (state: ForumFollowState) => void) {
  return useAction(async (forumId: string, follow: boolean) => {
    const state = await (follow ? followForum(forumId) : unfollowForum(forumId));
    recordFollow(state);
    onChanged?.(state);
    return state;
  });
}
