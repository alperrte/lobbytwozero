"use client";

import { useSearchParams } from "next/navigation";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { filtersToSearch, parseFilters } from "../services/event-query";
import type { EventFilters } from "../types/event.types";

/** Filtreler URL'den okunur ve URL'ye yazılır (paylaşılabilir; geri/ileri çalışır, sayfa en üste kaymaz). */
export function useEventFilters(pathname: "/events" | "/events/calendar", extra: Record<string, string> = {}) {
  const params = useSearchParams();
  const router = useRouter();
  const filters = parseFilters(new URLSearchParams(params.toString()));
  const key = new URLSearchParams(Object.entries(filtersToSearch(filters)).flatMap(([name, value]) => (Array.isArray(value) ? value.map((item) => [name, item]) : [[name, value]]))).toString();
  function setFilters(next: EventFilters, nextExtra: Record<string, string> = extra) {
    router.replace({ pathname, query: filtersToSearch(next, nextExtra) }, { scroll: false });
  }
  return { filters, key, params, setFilters };
}
