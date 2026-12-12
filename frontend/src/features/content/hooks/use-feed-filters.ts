"use client";

import { useSearchParams } from "next/navigation";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { filtersToSearch, parseFilters } from "../services/content-query";
import type { FeedFilters } from "../types/content.types";

/** Akış filtreleri URL'den okunur ve URL'ye yazılır (paylaşılabilir; geri/ileri çalışır, sayfa en üste kaymaz). */
export function useFeedFilters(pathname: "/news" | "/news/announcements") {
  const params = useSearchParams();
  const router = useRouter();
  const filters = parseFilters(params);
  const key = new URLSearchParams(filtersToSearch(filters)).toString();
  function setFilters(next: FeedFilters) {
    const query = filtersToSearch(next);
    if (new URLSearchParams(query).toString() === key) return;
    router.replace({ pathname, query }, { scroll: false });
  }
  return { filters, key, setFilters };
}
