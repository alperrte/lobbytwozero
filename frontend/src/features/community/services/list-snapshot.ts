/**
 * Community listelerinin (akış, forum sayfası) bellek içi anlık görüntüsü; depoya yazılmaz. Gönderi detayından geri
 * dönünce yüklenmiş sayfalar ve kaydırma konumu geri gelir, liste yeniden istenmez. Veri değiştiren her Community isteği
 * (oluştur/düzenle/sil/yeniden paylaş/forum takibi) tüm anlık görüntüleri geçersiz kılar; oy ve yorum sayaçları için kısa
 * bir ömür (TTL) uygulanır.
 */
type ListSnapshot<T> = { items: T[]; nextCursor: string | null; scrollY: number; savedAt: number };

/** Anlık görüntünün ömrü (ms); dolunca liste yeniden istenir. */
export const LIST_SNAPSHOT_TTL_MS = 2 * 60 * 1000;
const store = new Map<string, ListSnapshot<unknown>>();

/** Yüklenmiş sayfaları `key` altında saklar; kaydedilmiş kaydırma konumu varsa korunur, yoksa `scrollY` yazılır. */
export function saveListSnapshot<T>(key: string, items: T[], nextCursor: string | null, scrollY: number): void {
  const previous = store.get(key);
  // Kaydırma konumu ayrı tutulur: liste değişince (ör. oy) son kullanıcı konumu korunur.
  store.set(key, { items, nextCursor, scrollY: previous ? previous.scrollY : scrollY, savedAt: Date.now() });
}

/** `key` için ömrü dolmamış anlık görüntüyü döndürür; süresi dolmuşsa siler ve `undefined` döner. */
export function loadListSnapshot<T>(key: string, now: number = Date.now()): ListSnapshot<T> | undefined {
  const snapshot = store.get(key);
  if (!snapshot) return undefined;
  if (now - snapshot.savedAt > LIST_SNAPSHOT_TTL_MS) {
    store.delete(key);
    return undefined;
  }
  return snapshot as ListSnapshot<T>;
}

/** Yalnız kaydırma konumunu günceller (liste ve ömür değişmez). */
export function rememberListScroll(key: string, scrollY: number): void {
  const snapshot = store.get(key);
  if (snapshot) snapshot.scrollY = scrollY;
}

/** Tek listenin anlık görüntüsünü siler (ör. elle yenileme). */
export function dropListSnapshot(key: string): void {
  store.delete(key);
}

/** Tüm liste anlık görüntülerini siler; veri değiştiren her istek bunu çağırır. */
export function invalidateListSnapshots(): void {
  store.clear();
}
