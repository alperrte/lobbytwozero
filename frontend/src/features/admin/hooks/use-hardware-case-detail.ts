import { useHardwareQuery } from "@/features/hardware/hooks/use-hardware-query";
import { hardwareApi } from "@/features/hardware/services/hardware-api";
import type { DealModerationDetail, ReviewModerationDetail } from "@/features/hardware/types/hardware";
import type { HardwareCase } from "../types/moderation.types";

export type HardwareCaseContent =
  | { kind: "review"; detail: ReviewModerationDetail }
  | { kind: "deal"; detail: DealModerationDetail };

/**
 * Donanım vakasının içeriği ve rapor sayfası. Vakanın durumu, bekleyen kararı ya da rapor sayısı değişince ayrıntı
 * yeniden okunur; aynı hedefin önceki verisi yenisi gelene kadar ekranda kalır.
 */
export function useHardwareCaseDetail(item: HardwareCase, page: number) {
  const { targetType, targetId, status, pendingAction, reportCount } = item;
  return useHardwareQuery<HardwareCaseContent>(
    `moderation:${targetType}:${targetId}:${status}:${pendingAction}:${reportCount}:${page}`,
    async (signal) => targetType === "HARDWARE_REVIEW"
      ? { kind: "review", detail: await hardwareApi.moderationReview(targetId, page, signal) }
      : { kind: "deal", detail: await hardwareApi.moderationDeal(targetId, page, signal) },
    true,
    `${targetType}:${targetId}`
  );
}
