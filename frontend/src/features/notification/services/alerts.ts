/**
 * Yeni bildirim uyarıları: kısa bir ton ve (sekme arkadayken, izin varsa) tarayıcı bildirimi. Ses dosyası yoktur, ton
 * tarayıcıda üretilir. Destek yoksa ya da tarayıcı engellerse sessizce geçilir; zil yine güncellenir.
 */
const CLAIMED_KEY = "ltz.notifications.alerted";
const CLAIMED_LIMIT = 50;

let audio: AudioContext | null = null;

/** Birden çok sekme açıkken aynı bildirim için yalnız bir sekme uyarır. */
export function claimAlert(key: string): boolean {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(CLAIMED_KEY) ?? "[]");
    const claimed = Array.isArray(stored) ? stored.filter((item): item is string => typeof item === "string") : [];
    if (claimed.includes(key)) return false;
    localStorage.setItem(CLAIMED_KEY, JSON.stringify([...claimed, key].slice(-CLAIMED_LIMIT)));
    return true;
  } catch {
    return true; // Depolama kapalıysa her sekme kendisi uyarır.
  }
}

export function playChime(): void {
  if (typeof AudioContext === "undefined") return;
  audio ??= new AudioContext();
  // Kullanıcı henüz sayfayla etkileşmediyse tarayıcı sesi bekletir.
  if (audio.state === "suspended") void audio.resume().catch(() => undefined);
  const oscillator = audio.createOscillator();
  const gain = audio.createGain();
  const start = audio.currentTime;
  oscillator.frequency.value = 880;
  gain.gain.setValueAtTime(0.12, start);
  gain.gain.exponentialRampToValueAtTime(0.001, start + 0.25);
  oscillator.connect(gain);
  gain.connect(audio.destination);
  oscillator.start(start);
  oscillator.stop(start + 0.25);
}

const supported = () => typeof Notification !== "undefined";

/** Tarayıcı izni yalnız bir kullanıcı hareketiyle ve henüz sorulmadıysa istenir. */
export function askPermission(): void {
  if (supported() && Notification.permission === "default") void Notification.requestPermission();
}

export function showBrowserNotification(title: string, open: () => void): void {
  if (!supported() || Notification.permission !== "granted" || document.hasFocus()) return;
  const notification = new Notification(title);
  notification.onclick = () => {
    window.focus();
    open();
    notification.close();
  };
}
