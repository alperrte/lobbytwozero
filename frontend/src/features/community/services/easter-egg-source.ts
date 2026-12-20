/** Kaynak bağlantısının izin verilen en uzun uzunluğu (hem ham metin hem normalleştirilmiş adres için). */
const MAX_SOURCE_LENGTH = 500;
/** Paskalya yumurtası gövdesinin son satırının öneki: `Source: <https adresi>`. */
const SOURCE_PREFIX = "Source:";

/**
 * Paskalya yumurtası kaynak bağlantısını doğrular: yalnız https, kullanıcı adı/parola içermeyen ve en çok 500 karakterlik
 * adres kabul edilir. Geçerliyse normalleştirilmiş adres, değilse `null` döner.
 */
export function easterEggSource(value: string): string | null {
  if (value.length > MAX_SOURCE_LENGTH) return null;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password && url.href.length <= MAX_SOURCE_LENGTH ? url.href : null;
  } catch {
    return null;
  }
}

/**
 * Gönderi gövdesini açıklama ve kaynak olarak ayırır. Kaynak, gövdenin SON satırı `Source: <adres>` biçimindeyse ve adres
 * geçerliyse çıkarılır; aksi halde gövde olduğu gibi açıklama olur ve `source` `null` kalır.
 */
export function splitEasterEggBody(body: string) {
  const content = body.trimEnd();
  const lastBreak = content.lastIndexOf("\n");
  const lastLine = content.slice(lastBreak + 1);
  const source = lastBreak >= 0 && lastLine.startsWith(SOURCE_PREFIX) ? easterEggSource(lastLine.slice(SOURCE_PREFIX.length).trim()) : null;
  return { description: source ? content.slice(0, lastBreak).trimEnd() : body, source };
}

/** `splitEasterEggBody`'nin tersi: açıklama ve kaynaktan gönderi gövdesini kurar (`açıklama`, boş satır, `Source: adres`). */
export function easterEggBody(description: string, source: string): string {
  return `${description.trim()}\n\n${SOURCE_PREFIX} ${source}`;
}
