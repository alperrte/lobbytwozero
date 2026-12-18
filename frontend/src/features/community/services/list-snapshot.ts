/**
 * Community listelerinin (akış, forum sayfası) bellek içi anlık görüntüsü; depoya yazılmaz. Gönderi detayından geri
 * dönünce yüklenmiş sayfalar ve kaydırma konumu geri gelir, liste yeniden istenmez. Veri değiştiren her Community isteği
 * (oluştur/düzenle/sil/yeniden paylaş/forum takibi) tüm anlık görüntüleri geçersiz kılar; oy ve yorum sayaçları için kısa
 * bir ömür (TTL) uygulanır.
 */
export type ListSnapshot<T> = { items: T[]; nextCursor: string | null; scrollY: number; savedAt: number };

export const LIST_SNAPSHOT_TTL_MS = 2 * 60 * 1000;
const store = new Map<string, ListSnapshot<unknown>>();

export function saveListSnapshot<T>(key: string, items: T[], nextCursor: string | null, scrollY: number): void {
  const previous = store.get(key);
  // Kaydırma konumu ayrı tutulur: liste değişince (ör. oy) son kullanıcı konumu korunur.
  store.set(key, { items, nextCursor, scrollY: previous ? previous.scrollY : scrollY, savedAt: Date.now() });
}

export function loadListSnapshot<T>(key: string, now: number = Date.now()): ListSnapshot<T> | undefined {
  const snapshot = store.get(key);
  if (!snapshot) return undefined;
  if (now - snapshot.savedAt > LIST_SNAPSHOT_TTL_MS) {
    store.delete(key);
    return undefined;
  }
  return snapshot as ListSnapshot<T>;
}

export function rememberListScroll(key: string, scrollY: number): void {
  const snapshot = store.get(key);
  if (snapshot) snapshot.scrollY = scrollY;
}

export function dropListSnapshot(key: string): void {
  store.delete(key);
}

export function invalidateListSnapshots(): void {
  store.clear();
}
