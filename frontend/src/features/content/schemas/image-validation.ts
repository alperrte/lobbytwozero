import { ACCEPTED_IMAGE_TYPES, LIMITS } from "./content.schema";

/**
 * Görsel ön doğrulaması. Sınırlar content-service `ContentImage`/`ImageSanitizer` sabitleriyle aynıdır: içerik başına 6 görsel,
 * dosya başına 2 MiB, en çok 6000 px kenar ve 12 milyon piksel, yalnız gerçek içeriği JPEG/PNG olan dosyalar. Sunucu görseli
 * yeniden kodlar ve son kararı verir (413/415/422); bu katman kullanıcıyı yüklemeden önce bilgilendirir.
 */
type ImageRejectionReason = "type" | "size" | "empty" | "duplicate" | "count" | "dimensions" | "unreadable";
export type ImageRejection = { name: string; reason: ImageRejectionReason };

/** Yüklenmeyi bekleyen yerel görsel: dosya, önizleme adresi, boyutlar ve yükleme sırasında gönderilecek alternatif metinler. */
export type PendingImage = { key: string; file: File; url: string; width: number; height: number; altTr: string; altEn: string };

/** Aynı dosyanın ikinci kez eklenmesini yakalamak için ad, boyut ve son değişiklik zamanından türeyen imza. */
export function fileSignature(file: File): string {
  return `${file.name}|${file.size}|${file.lastModified}`;
}

/** Genişlik/yükseklik pozitif, kenar `imageSide` ve toplam piksel `imagePixels` sınırı içinde mi (sunucu `ImageSanitizer` sınırlarıyla aynı). */
export function dimensionsAllowed(width: number, height: number): boolean {
  return width > 0 && height > 0 && width <= LIMITS.imageSide && height <= LIMITS.imageSide && width * height <= LIMITS.imagePixels;
}

/** İlk baytlardan gerçek biçim: uzantı ve `type` yanıltabilir, sunucu da içeriğe bakar. */
export function sniffImageKind(bytes: Uint8Array): "jpeg" | "png" | "other" {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "jpeg";
  const png = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
  if (bytes.length >= png.length && png.every((value, index) => bytes[index] === value)) return "png";
  return "other";
}

/** Dosya meta verisiyle yapılan eşzamanlı kontroller (boş, tür, boyut, yinelenen, kalan yer). Sıra korunur. */
export function classifyFiles(files: readonly File[], known: ReadonlySet<string>, slotsLeft: number) {
  const candidates: File[] = [];
  const rejected: ImageRejection[] = [];
  const seen = new Set(known);
  for (const file of files) {
    const signature = fileSignature(file);
    if (file.size === 0) rejected.push({ name: file.name, reason: "empty" });
    else if (!(ACCEPTED_IMAGE_TYPES as readonly string[]).includes(file.type)) rejected.push({ name: file.name, reason: "type" });
    else if (file.size > LIMITS.imageBytes) rejected.push({ name: file.name, reason: "size" });
    else if (seen.has(signature)) rejected.push({ name: file.name, reason: "duplicate" });
    else if (candidates.length >= slotsLeft) rejected.push({ name: file.name, reason: "count" });
    else {
      seen.add(signature);
      candidates.push(file);
    }
  }
  return { candidates, rejected };
}

/** Tarayıcıda çözülmüş görsel: önizleme için geçici nesne adresi ve gerçek piksel boyutları. */
type DecodedImage = { url: string; width: number; height: number };

/** Dosyayı `Image` ile çözer; okunamayan dosyada nesne adresi bırakılır ve `null` döner (hata fırlatılmaz). */
function decodeImage(file: File): Promise<DecodedImage | null> {
  return new Promise((resolve) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => resolve({ url, width: image.naturalWidth, height: image.naturalHeight });
    image.onerror = () => {
      URL.revokeObjectURL(url);
      resolve(null);
    };
    image.src = url;
  });
}

/** Dosyanın ilk 12 baytı (biçim imzası için yeterli); okunamazsa `null` (bu durumda yalnız çözme denetimi uygulanır). */
async function readHead(file: File): Promise<Uint8Array | null> {
  try {
    return new Uint8Array(await file.slice(0, 12).arrayBuffer());
  } catch {
    return null;
  }
}

/** Bekleyen görsellere kararlı `pending-N` anahtarı vermek için sayaç (liste anahtarı ve silme hedefi). */
let sequence = 0;

/**
 * Seçilen dosyaları sırayla doğrular ve çözer: önce meta veri denetimi (`classifyFiles`), sonra gerçek biçim imzası, en son
 * çözme ve boyut sınırı. Bir dosyanın reddi diğerlerini etkilemez. `remoteCount` sunucuda zaten kayıtlı görsel sayısıdır
 * (6 görsel sınırına dahil). `decode` yalnız testlerde değiştirilir.
 */
export async function prepareImages(
  files: readonly File[],
  existing: readonly PendingImage[],
  remoteCount: number,
  decode: (file: File) => Promise<DecodedImage | null> = decodeImage
): Promise<{ added: PendingImage[]; rejected: ImageRejection[] }> {
  const slotsLeft = Math.max(0, LIMITS.images - remoteCount - existing.length);
  const { candidates, rejected } = classifyFiles(files, new Set(existing.map((image) => fileSignature(image.file))), slotsLeft);
  const added: PendingImage[] = [];
  for (const file of candidates) {
    const head = await readHead(file);
    if (head && sniffImageKind(head) === "other") {
      rejected.push({ name: file.name, reason: "type" });
      continue;
    }
    const decoded = await decode(file);
    if (!decoded) {
      rejected.push({ name: file.name, reason: "unreadable" });
    } else if (!dimensionsAllowed(decoded.width, decoded.height)) {
      URL.revokeObjectURL(decoded.url);
      rejected.push({ name: file.name, reason: "dimensions" });
    } else {
      sequence += 1;
      added.push({ key: `pending-${sequence}`, file, url: decoded.url, width: decoded.width, height: decoded.height, altTr: "", altEn: "" });
    }
  }
  return { added, rejected };
}

/** Eklenmemiş görselin önizleme nesne adresini serbest bırakır (kaldırma, yükleme sonrası ve bileşen kapanışında). */
export function releasePendingImage(image: PendingImage): void {
  URL.revokeObjectURL(image.url);
}
