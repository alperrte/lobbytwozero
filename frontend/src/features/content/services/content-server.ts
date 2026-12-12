import { cache } from "react";
import { apiRequest } from "@/shared/lib/api/client";
import { isUuid, toDetail } from "./content-api";
import type { ContentDetail, ContentLocale } from "../types/content.types";

/**
 * YALNIZ SUNUCU BİLEŞENLERİNDEN (`src/app` altındaki sayfa dosyaları) çağrılır.
 * Haber detayının sunucu tarafı okuması (SEO: başlık, açıklama, Open Graph, JSON-LD ve ilk HTML). İstek çerez taşımaz:
 * yanıt yalnız misafirin görebildiği YAYIMLANMIŞ içeriktir, taslak ya da kişiye özel veri sayfaya veya metadata'ya sızmaz.
 * Önbelleğe alınmaz (moderasyonla kaldırılan içerik bir sonraki istekte görünmez). Hata `null` döner; sayfa istemci tarafında
 * oturumlu okumaya düşer (sahibin taslak önizlemesi) ve indekslenmez.
 */
export const fetchPublishedContent = cache(async (contentId: string, locale: ContentLocale): Promise<ContentDetail | null> => {
  if (!isUuid(contentId)) return null;
  try {
    const detail = toDetail(
      await apiRequest<unknown>(`/api/v1/content/contents/${contentId}?locale=${locale}`, {
        cache: "no-store",
        credentials: "omit",
        skipSessionRefresh: true,
        headers: { Accept: "application/json" }
      })
    );
    return detail.status === "PUBLISHED" ? detail : null;
  } catch {
    return null;
  }
});

/** Yazarın herkese açık adı (User toplu kartı, misafir olarak). Bulunamazsa `null`: ad uydurulmaz. */
export const fetchPublicAuthorName = cache(async (authorId: string): Promise<string | null> => {
  if (!isUuid(authorId)) return null;
  try {
    const response = await apiRequest<{ items?: Array<{ userId?: unknown; displayName?: unknown; username?: unknown }> }>(
      "/api/v1/user/profiles/batch",
      {
        method: "POST",
        cache: "no-store",
        credentials: "omit",
        skipSessionRefresh: true,
        headers: { "Content-Type": "application/json", Accept: "application/json" },
        body: JSON.stringify({ userIds: [authorId] })
      }
    );
    const card = response.items?.find((item) => item.userId === authorId);
    const name = typeof card?.displayName === "string" && card.displayName.trim() ? card.displayName : card?.username;
    return typeof name === "string" && name.trim() ? name.trim() : null;
  } catch {
    return null;
  }
});
