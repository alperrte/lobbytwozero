import { searchGames } from "./content-api";

/**
 * Birleşik haber aramasının oyun adı tarafı: arama metni Game Service'in mevcut yerel katalog aramasına
 * (`GET /api/v1/game/games/search`, anonim, en çok 8 sonuç) gider ve eşleşen oyun kimlikleri akış sorgusuna
 * `matchGameIds` olarak eklenir. Oyun listesi hiçbir zaman toptan çekilmez; yalnız kullanıcı arama yaptığında istenir.
 *
 * - Aynı metin için tek istek: sonuç (ya da süren istek) sayfa ömrü boyunca en çok `CACHE_LIMIT` arama için bellekte tutulur.
 * - Bir çağıranın iptali ortak isteği iptal etmez (aynı aramayı bekleyen başka liste olabilir); iptal eden yalnız bekleyişi bırakır.
 * - Game Service hatası aramayı bozmaz: oyun eşleşmesi boş kabul edilir (metin araması yine çalışır) ve hata önbelleğe yazılmaz.
 */
const CACHE_LIMIT = 30;
const cache = new Map<string, Promise<string[]>>();

/** Önbellek anahtarı: büyük/küçük harf ve kenar boşlukları önemsizdir (oyun adları çoğunlukla Latin; "I" → "i"). */
const keyOf = (q: string) => q.trim().replace(/\s+/g, " ").toLowerCase();

function lookup(q: string): Promise<string[]> {
  const key = keyOf(q);
  const cached = cache.get(key);
  if (cached) {
    // En son kullanılan sona taşınır (basit LRU).
    cache.delete(key);
    cache.set(key, cached);
    return cached;
  }
  const request = searchGames(q.trim()).then(
    (games) => games.map((game) => game.gameId),
    () => {
      cache.delete(key);
      return [] as string[];
    }
  );
  cache.set(key, request);
  while (cache.size > CACHE_LIMIT) cache.delete(cache.keys().next().value as string);
  return request;
}

/**
 * Arama metnine uyan oyun kimlikleri (akış sorgusundaki `matchGameIds`). İki karakterden kısa metin oyun araması yapmaz
 * (boş döner). `signal` yalnız bu çağıranın bekleyişini iptal eder.
 */
export function matchGames(q: string, signal?: AbortSignal): Promise<string[]> {
  if (keyOf(q).length < 2) return Promise.resolve([]);
  const shared = lookup(q);
  if (!signal) return shared;
  return new Promise<string[]>((resolve, reject) => {
    if (signal.aborted) return reject(new DOMException("Aborted", "AbortError"));
    signal.addEventListener("abort", () => reject(new DOMException("Aborted", "AbortError")), { once: true });
    shared.then(resolve, reject);
  });
}

/** Yalnız testler. */
export function resetGameMatchCache() {
  cache.clear();
}
