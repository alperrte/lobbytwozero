/**
 * Bağımlılıksız, en küçük ustar (POSIX tar) yazıcı ve okuyucu.
 * Yalnız düz dosya kaydı yazar ve okur; klasör, bağlantı ve uzun ad desteklenmez (test verisi paketi için yeterli).
 */
const BLOCK = 512;
const NAME_PATTERN = /^[a-z0-9][a-z0-9_.-]{0,99}$/;

function octal(value, width) {
  return value.toString(8).padStart(width - 1, "0") + "\0";
}

function checksum(header) {
  let sum = 0;
  for (let i = 0; i < BLOCK; i++) sum += i >= 148 && i < 156 ? 32 : header[i];
  return sum;
}

/** Kayıt adı yalnız küçük harf, rakam, `_`, `.`, `-` içerebilir; klasör veya `..` kabul edilmez. */
export function assertEntryName(name) {
  if (!NAME_PATTERN.test(name) || name.includes("..")) throw new Error(`Geçersiz tar kaydı adı: ${name}`);
}

/** entries: [{ name, data: Buffer }] → tar içeriği (Buffer). mtime sabit verilebilir (deterministik çıktı). */
export function packTar(entries, mtime = 0) {
  const parts = [];
  for (const { name, data } of entries) {
    assertEntryName(name);
    const header = Buffer.alloc(BLOCK);
    header.write(name, 0, "utf8");
    header.write(octal(0o644, 8), 100);
    header.write(octal(0, 8), 108);
    header.write(octal(0, 8), 116);
    header.write(octal(data.length, 12), 124);
    header.write(octal(Math.floor(mtime / 1000), 12), 136);
    header.write("0", 156);
    header.write("ustar\0", 257);
    header.write("00", 263);
    header.write(octal(checksum(header), 7) + " ", 148);
    parts.push(header, data, Buffer.alloc((BLOCK - (data.length % BLOCK)) % BLOCK));
  }
  parts.push(Buffer.alloc(BLOCK * 2));
  return Buffer.concat(parts);
}

/** tar içeriği → Map(ad → Buffer). Bozuk başlık, yinelenen ad veya düz dosya dışı kayıt hata verir. */
export function readTar(buffer) {
  const files = new Map();
  let offset = 0;
  while (offset + BLOCK <= buffer.length) {
    const header = buffer.subarray(offset, offset + BLOCK);
    if (header.every((byte) => byte === 0)) return files;
    const field = (start, length) => header.subarray(start, start + length).toString("utf8").replace(/\0.*$/s, "").trim();
    const name = field(0, 100);
    const size = Number.parseInt(field(124, 12), 8);
    const stored = Number.parseInt(field(148, 8), 8);
    if (field(257, 6) !== "ustar" || stored !== checksum(header) || !Number.isSafeInteger(size) || size < 0) {
      throw new Error("tar başlığı bozuk");
    }
    const type = String.fromCharCode(header[156]);
    if (type !== "0" && type !== "\0") throw new Error(`Desteklenmeyen tar kaydı: ${name}`);
    assertEntryName(name);
    if (files.has(name)) throw new Error(`Yinelenen tar kaydı: ${name}`);
    const start = offset + BLOCK;
    if (start + size > buffer.length) throw new Error("tar dosyası eksik");
    files.set(name, buffer.subarray(start, start + size));
    offset = start + Math.ceil(size / BLOCK) * BLOCK;
  }
  throw new Error("tar dosyası eksik (bitiş bloğu yok)");
}
