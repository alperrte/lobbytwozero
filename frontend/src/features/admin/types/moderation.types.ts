/** Admin Service moderasyon kuyruğu (`/api/v1/admin/moderation/cases`, `docs/api.md` → `## ADMIN`). */
export type Decision = "HIDE" | "RESTORE" | "DISMISS";

export type CaseStatus = "OPEN" | "RESOLVED" | "DISMISSED";

export type HardwareTargetType = "HARDWARE_REVIEW" | "DEAL_POST";

export type Case = {
  id: string;
  sourceService: "community-service" | "content-service" | "hardware-service";
  /** Community: POST, COMMENT; Content (haberler): NEWS, NEWS_COMMENT; Hardware: HARDWARE_REVIEW, DEAL_POST. */
  targetType: "POST" | "COMMENT" | "NEWS" | "NEWS_COMMENT" | HardwareTargetType;
  targetId: string;
  /** Yalnız gönderi vakasında dolu. */
  postId: string | null;
  authorId: string;
  reportCount: number;
  status: CaseStatus;
  pendingAction: Decision | null;
  failedAction: Decision | null;
  /**
   * Son kararın neden başarısız olduğu (yalnız failedAction doluyken). ATTEMPTS_EXHAUSTED geçici hatalarla
   * deneme hakkının bittiğini; diğerleri hedef servisin kalıcı iş kuralı reddini belirtir.
   */
  failureReason?: FailureReason | null;
  /** Haber yorumu vakasında yorumun ait olduğu haber; diğerlerinde null (eski yanıtta alan yoksa undefined). */
  contextId?: string | null;
};

export type FailureReason = "ATTEMPTS_EXHAUSTED" | "HARDWARE_PRODUCT_INACTIVE" | "TARGET_REJECTED";

export type HardwareCase = Case & { targetType: HardwareTargetType };

export function isHardwareCase(item: Case): item is HardwareCase {
  return item.targetType === "HARDWARE_REVIEW" || item.targetType === "DEAL_POST";
}
