import type { DealLinkPreview } from "../types/hardware";
import { checkDealImage } from "./deal-image";

/** Bağlantıdan gelen metin, form kurallarına (düz metin, üst sınır) indirgenir. */
export function dealLinkText(value: string | null, max: number): string {
  return (value ?? "").replace(/[<>]/g, "").trim().slice(0, max).trim();
}

/** Sunucunun temizlediği görsel baytlarını form dosyasına çevirir; tür/boyut uymuyorsa ya da bozuksa `undefined`. */
export function dealLinkImage(image: DealLinkPreview["image"]): File | undefined {
  if (!image) return undefined;
  try {
    const bytes = Uint8Array.from(atob(image.base64), (char) => char.charCodeAt(0));
    const file = new File([bytes], image.mimeType === "image/png" ? "kampanya.png" : "kampanya.jpg", { type: image.mimeType });
    return checkDealImage(file) ? undefined : file;
  } catch {
    return undefined;
  }
}
