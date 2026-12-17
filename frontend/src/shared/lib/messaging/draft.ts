/**
 * Başka bir ekrandan açılan birebir sohbet için hazır mesaj metni (ör. ilan kartındaki "Mesaj Gönder"). Metin adres
 * çubuğuna yazılmaz (dışarıdan bağlantıyla mesaj kutusu doldurulamasın diye), oturum deposunda bir kez okunmak üzere tutulur.
 * Depo kapalıysa sohbet boş açılır.
 */
const key = (recipientId: string) => `ltz.message-draft.${recipientId.toLowerCase()}`;

export function setMessageDraft(recipientId: string, text: string): void {
  try {
    window.sessionStorage.setItem(key(recipientId), text);
  } catch {
    // Depo yok ya da dolu: hazır metin yalnız kolaylıktır.
  }
}

export function takeMessageDraft(recipientId: string): string | null {
  try {
    const text = window.sessionStorage.getItem(key(recipientId));
    window.sessionStorage.removeItem(key(recipientId));
    return text;
  } catch {
    return null;
  }
}
