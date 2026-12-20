"use client";

import { useSearchParams } from "next/navigation";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { filtersToSearch, parseFilters } from "../services/content-query";
import type { FeedFilters } from "../types/content.types";

/**
 * Topluluk → Haberler akış filtreleri URL'den okunur ve URL'ye yazılır (paylaşılabilir; geri/ileri çalışır, sayfa en üste
 * kaymaz). Aynı filtreye yeniden yazmak adresi değiştirmez; böylece gereksiz yeniden yükleme ve API isteği olmaz.
 */
export function useFeedFilters() {
  const params = useSearchParams();
  const router = useRouter();
  const filters = parseFilters(params);
  // `key` süzgeçlerin kanonik metnidir: liste anahtarı olarak kullanılır, sıralama farkı gereksiz yeniden yüklemeye yol açmaz.
  const key = new URLSearchParams(filtersToSearch(filters)).toString();
  function setFilters(next: FeedFilters) {
    const query = filtersToSearch(next);
    if (new URLSearchParams(query).toString() === key) return;
    router.replace({ pathname: "/community/news", query }, { scroll: false });
  }
  return { filters, key, setFilters };
}
