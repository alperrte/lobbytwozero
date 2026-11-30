"use client";

import { hardwareApi } from "@/features/hardware";
import { usePerformanceQuery } from "../hooks/use-performance-query";

export type Computer = { id: string; name: string };

/** The caller's saved computers (Bilgisayarlarım). The first pages are enough for a picker. */
export function useComputers(accountId: string) {
  const result = usePerformanceQuery<Computer[]>(`computers:${accountId}`, async (signal) => {
    const items: Computer[] = [];
    for (let page = 0; page < 3; page++) {
      const response = await hardwareApi.profiles(page, signal);
      items.push(...response.items.map((item) => ({ id: item.id, name: item.name })));
      if (page + 1 >= response.totalPages) break;
    }
    return items;
  });
  return { computers: result.data ?? [], loading: result.loading, error: result.error };
}
