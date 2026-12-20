/**
 * Kayıttan doğrulama ekranına geçerken e-postayı BELLEKTE taşır: URL'ye (adres çubuğu, günlükler, Referer) ve
 * `localStorage`/`sessionStorage`'a yazılmaz. Sayfa yenilenirse kaybolur ve kullanıcı e-postayı yeniden yazar. Parola
 * burada tutulmaz. Yalnız tarayıcıda yazılır; sunucuda hiç yazılmadığı için kullanıcılar arasında sızıntı olmaz.
 */
let pendingEmail: string | null = null;
/** Bekleyen doğrulama bilgisi değişince haber verilecek dinleyiciler. */
const listeners = new Set<() => void>();

/** Tüm dinleyicilere değişikliği bildirir. */
function notify() {
  listeners.forEach((listener) => listener());
}

/** Doğrulama bekleyen e-postayı yalnız bellekte tutar (sayfa yenilenince kaybolur). */
export function rememberPendingEmail(email: string): void {
  pendingEmail = email;
  notify();
}

/** Bekleyen e-postayı siler. */
export function clearPendingEmail(): void {
  pendingEmail = null;
  notify();
}

/**
 * Steam hesabı için tek kullanımlık doğrulama kanıtı (parola yerine). Aynı kurallar: yalnız bellekte, URL/depoya yazılmaz.
 */
let pendingProof: string | null = null;

/** Dış giriş sonrası doğrulama kanıtını yalnız bellekte tutar. */
export function rememberPendingProof(proof: string): void {
  pendingProof = proof;
  notify();
}

/** Bekleyen kanıtı siler. */
export function clearPendingProof(): void {
  pendingProof = null;
  notify();
}

/** `useSyncExternalStore` için bekleyen kanıt deposu. */
export const pendingProofStore = {
  subscribe(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
  getSnapshot: (): string | null => pendingProof,
  getServerSnapshot: (): string | null => null
};

/** `useSyncExternalStore` için: sunucu görüntüsü her zaman `null`'dır (hidrasyon uyuşmazlığı olmaz). */
export const pendingEmailStore = {
  subscribe(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
  getSnapshot: (): string | null => pendingEmail,
  getServerSnapshot: (): string | null => null
};
