import type { DealPost } from "../types/hardware";

/**
 * İndirim yüzdesi yalnız eski ve yeni fiyat ikisi de geçerliyse (0'dan büyük, yeni < eski) hesaplanır; aksi halde
 * rozet gösterilmez.
 */
export function dealDiscountPercent(post: Pick<DealPost, "oldPrice" | "newPrice">): number | undefined {
  const { oldPrice, newPrice } = post;
  if (oldPrice === null || newPrice === null || !(oldPrice > 0) || !(newPrice > 0) || newPrice >= oldPrice) return undefined;
  const percent = Math.round(((oldPrice - newPrice) / oldPrice) * 100);
  return percent >= 1 ? Math.min(percent, 99) : undefined;
}

/** Gösterilecek fiyat var mı (0 veya boş fiyat "ücretsiz/0 TL" gibi uydurulmaz). */
export function hasDealPrice(post: Pick<DealPost, "newPrice" | "oldPrice">): boolean {
  return (post.newPrice !== null && post.newPrice > 0) || (post.oldPrice !== null && post.oldPrice > 0);
}
