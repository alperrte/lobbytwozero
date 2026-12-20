import type { PostView } from "../types/community.types";
import { LIST_SNAPSHOT_TTL_MS } from "./list-snapshot";

/**
 * "Gönderilerim" listesinin bellek içi anlık görüntüsü (depoya yazılmaz): detaydan ya da düzenlemeden dönünce yüklenmiş
 * sayfalar ve kaydırma konumu geri gelir. Veri değiştiren her Community isteği (oluştur/düzenle/sil/yeniden paylaş/görsel)
 * anlık görüntüyü geçersiz kılar; beğeni ve yorum sayaçları için kısa bir ömür (TTL) uygulanır.
 */
type MyPostsSnapshot = { items: PostView[]; nextCursor: string | null; scrollY: number; savedAt: number };

/** Anlık görüntü ömrü; akış/forum listeleriyle aynıdır (`LIST_SNAPSHOT_TTL_MS`). */
export const SNAPSHOT_TTL_MS = LIST_SNAPSHOT_TTL_MS;
const store = new Map<string, MyPostsSnapshot>();

/** Yüklenmiş sayfaları ve kaydırma konumunu `key` altında saklar. */
export function saveSnapshot(key: string, items: PostView[], nextCursor: string | null, scrollY: number): void {
  store.set(key, { items, nextCursor, scrollY, savedAt: Date.now() });
}

/** `key` için ömrü dolmamış anlık görüntüyü döndürür; süresi dolmuşsa siler ve `undefined` döner. */
export function loadSnapshot(key: string, now: number = Date.now()): MyPostsSnapshot | undefined {
  const snapshot = store.get(key);
  if (!snapshot) return undefined;
  if (now - snapshot.savedAt > SNAPSHOT_TTL_MS) {
    store.delete(key);
    return undefined;
  }
  return snapshot;
}

/** Yalnız kaydırma konumunu günceller (listeyi ve ömrünü değiştirmez). */
export function rememberScroll(key: string, scrollY: number): void {
  const snapshot = store.get(key);
  if (snapshot) snapshot.scrollY = scrollY;
}

/** "Gönderilerim" anlık görüntülerinin hepsini siler; veri değiştiren her istek bunu çağırır. */
export function invalidateMyPosts(): void {
  store.clear();
}
