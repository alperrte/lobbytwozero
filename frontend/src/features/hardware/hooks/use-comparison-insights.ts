"use client";

import { hardwareApi } from "../services/hardware-api";
import type { ComparisonInsights } from "../types/hardware";
import { useHardwareQuery } from "./use-hardware-query";

/** Karşılaştırma tablosundaki ürün kimlikleriyle (2-4, aynı kategori) ölçüt notlarını ister; `enabled` false iken istek yapılmaz. */
export function useComparisonInsights(productIds: string[], enabled: boolean) {
  return useHardwareQuery<ComparisonInsights>(`insights:${productIds.join(",")}`, (signal) => hardwareApi.comparisonInsights(productIds, signal), enabled);
}
