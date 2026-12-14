/**
 * Sağ alta küçültülen sohbetler ve küçültme/kapatmada dönülecek sayfa. Sekme belleğinde (`sessionStorage`) tutulur;
 * anahtar hesaba özeldir, mesaj içeriği saklanmaz.
 */
export type DockedChat = { id: string; title: string };

export const MAX_DOCKED = 3;

const CHANGED = "ltz:messages-dock-changed";
const RETURN_KEY = "ltz.messages.return";
const dockKey = (meId: string) => `ltz.messages.dock.${meId}`;
const EMPTY: DockedChat[] = [];
const cache = new Map<string, { raw: string; value: DockedChat[] }>();

/** `useSyncExternalStore` anlık görüntüsü: içerik değişmedikçe aynı dizi döner. */
export function readDock(meId: string): DockedChat[] {
  const raw = window.sessionStorage.getItem(dockKey(meId));
  if (!raw) return EMPTY;
  const cached = cache.get(meId);
  if (cached?.raw === raw) return cached.value;
  let value = EMPTY;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (Array.isArray(parsed)) {
      value = parsed.filter((item): item is DockedChat => typeof item?.id === "string" && typeof item?.title === "string");
    }
  } catch {
    // Bozuk kayıt yok sayılır.
  }
  cache.set(meId, { raw, value });
  return value;
}

export const emptyDock = () => EMPTY;

function write(meId: string, chats: DockedChat[]) {
  window.sessionStorage.setItem(dockKey(meId), JSON.stringify(chats));
  window.dispatchEvent(new Event(CHANGED));
}

export function subscribeDock(onChange: () => void) {
  window.addEventListener(CHANGED, onChange);
  return () => window.removeEventListener(CHANGED, onChange);
}

/** En yeni sona eklenir; {@link MAX_DOCKED} aşılırsa en eskisi düşer. */
export function dockChat(meId: string, chat: DockedChat) {
  write(meId, [...readDock(meId).filter((item) => item.id !== chat.id), chat].slice(-MAX_DOCKED));
}

export function undockChat(meId: string, id: string) {
  const chats = readDock(meId);
  if (chats.some((item) => item.id === id)) write(meId, chats.filter((item) => item.id !== id));
}

export function rememberReturnPath(path: string) {
  window.sessionStorage.setItem(RETURN_KEY, path);
}

/** Yalnız uygulama içi yol döner. */
export function returnPath(): string | null {
  const path = window.sessionStorage.getItem(RETURN_KEY);
  return path?.startsWith("/") && !path.startsWith("//") ? path : null;
}
