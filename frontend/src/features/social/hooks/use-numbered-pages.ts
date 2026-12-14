"use client";

import { useEffect, useState } from "react";
import type { PagedList } from "./use-paged-social-list";

/** Bir sayfada gösterilen öğe sayısı. */
export const SOCIAL_PAGE_SIZE = 20;

/** Listeyi sunucudan çekerken kullanılan adım (social-service üst sınırı). */
export const SOCIAL_FETCH_SIZE = 50;

/**
 * Numaralı sayfalar. Sosyal uçlar imleçlidir ve toplam döndürmez; bu yüzden liste sonuna kadar yüklenir ve istemcide bölünür
 * (arkadaş araması da böylece tüm listede çalışır). `items`: gösterilecek (ör. aramayla süzülmüş) öğeler.
 */
export function useNumberedPages<T>(list: PagedList<unknown>, items: readonly T[]) {
  const [page, setPage] = useState(1);
  const { loading, hasMore, loadingMore, loadMoreError, loadMore } = list;

  useEffect(() => {
    if (!loading && hasMore && !loadingMore && !loadMoreError) {
      loadMore();
    }
  });

  const pageCount = Math.max(1, Math.ceil(items.length / SOCIAL_PAGE_SIZE));
  // Öğe silinince sayfa sayısı azalabilir: son sayfanın ötesinde kalınmaz.
  const current = Math.min(page, pageCount);
  const visible = items.slice((current - 1) * SOCIAL_PAGE_SIZE, current * SOCIAL_PAGE_SIZE);
  return { visible, count: items.length, page: current, pageCount, setPage };
}
