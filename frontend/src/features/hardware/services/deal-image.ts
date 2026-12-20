import { ApiHttpError } from "@/shared/lib/api/client";

/** Sunucu politikasıyla aynı: yalnız JPEG/PNG, en çok 2 MiB (sunucu yine de bayt içeriğini doğrular). */
export const DEAL_IMAGE_MAX_BYTES = 2 * 1024 * 1024;
export const DEAL_IMAGE_TYPES = ["image/jpeg", "image/png"] as const;
export const DEAL_IMAGE_ACCEPT = DEAL_IMAGE_TYPES.join(",");

export type DealImageIssue = "empty" | "type" | "size" | "limit" | "gone" | "corrupt" | "dimensions" | "rejected" | "unavailable" | "generic";

/** Seçilen dosyanın tarayıcıdaki ön kontrolü; geçerliyse `undefined`. */
export function checkDealImage(file: { type: string; size: number }): Extract<DealImageIssue, "empty" | "type" | "size"> | undefined {
  if (!(DEAL_IMAGE_TYPES as readonly string[]).includes(file.type)) return "type";
  if (file.size === 0) return "empty";
  if (file.size > DEAL_IMAGE_MAX_BYTES) return "size";
  return undefined;
}

/** Sunucu hatasını kullanıcıya gösterilecek anlaşılır nedene çevirir (`deals.image.errors.<issue>`). */
export function dealImageIssue(error: unknown): DealImageIssue {
  if (!(error instanceof ApiHttpError)) return "generic";
  switch (error.code) {
    case "IMAGE_REJECTED": return "rejected";
    case "IMAGE_MODERATION_UNAVAILABLE": return "unavailable";
    case "IMAGE_EMPTY": return "empty";
    case "IMAGE_UNSUPPORTED_TYPE": return "type";
    case "IMAGE_TOO_LARGE": return "size";
    case "IMAGE_CORRUPT": return "corrupt";
    case "IMAGE_DIMENSIONS_EXCEEDED": return "dimensions";
    default: break;
  }
  if (error.status === 429) return "limit";
  if (error.status === 404) return "gone";
  if (error.status === 413) return "size";
  if (error.status === 415) return "type";
  return "generic";
}
