/**
 * Ekranda açık olan sohbetler. Mesajlaşma açtığı sohbeti burada işaretler; bildirim katmanı bu sohbetin bildirimini
 * kendiliğinden okundu yapar. İki özellik birbirini import etmez.
 */
const open = new Map<string, number>();
const listeners = new Set<() => void>();
let version = 0;

function emit() {
  version += 1;
  for (const listener of listeners) listener();
}

/** Sohbeti "ekranda" işaretler; dönen fonksiyon işareti kaldırır. */
export function viewConversation(conversationId: string): () => void {
  open.set(conversationId, (open.get(conversationId) ?? 0) + 1);
  emit();
  return () => {
    const count = (open.get(conversationId) ?? 0) - 1;
    if (count > 0) open.set(conversationId, count);
    else open.delete(conversationId);
    emit();
  };
}

export const isViewingConversation = (conversationId: string) => open.has(conversationId);

export function subscribeViewing(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export const viewingVersion = () => version;
