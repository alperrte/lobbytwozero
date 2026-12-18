import type { Forum, ReportReason } from "../types/community.types";
import { communityGet, communitySend } from "./community-http";

/**
 * Ortak yönetim panelinin Community bölümü için istemci (\`/api/v1/community/admin/**\`). Yetki kararı Community
 * sunucusundadır (MODERATOR veya ADMIN; diğerleri 403). Yanıtlar raporlayanın ve işlemi yapan moderatörün kimliğini taşımaz.
 */
export type ModerationTargetType = "POST" | "COMMENT";
export type ModerationAction = "HIDE" | "RESTORE" | "REMOVE" | "DISMISS";
export type ReportStatus = "OPEN" | "RESOLVED" | "DISMISSED";
export type ContentStatus = "VISIBLE" | "HIDDEN" | "DELETED";

export type AdminReportGroup = {
  targetType: ModerationTargetType;
  targetId: string;
  postId: string | null;
  authorId: string | null;
  /** İçerik artık yoksa null. */
  targetStatus: ContentStatus | null;
  preview: string | null;
  reportCount: number;
  reasons: Partial<Record<ReportReason, number>>;
  firstReportedAt: string;
  lastReportedAt: string;
};

export type AdminReportQueue = { items: AdminReportGroup[]; page: number; hasMore: boolean };

export type AdminTarget = {
  targetType: ModerationTargetType;
  targetId: string;
  postId: string;
  parentCommentId: string | null;
  authorId: string;
  status: ContentStatus;
  title: string | null;
  body: string | null;
  createdAt: string;
  updatedAt: string;
  reports: { id: string; reason: ReportReason; detail: string | null; status: ReportStatus; createdAt: string }[];
  history: { action: ModerationAction; reason: string; createdAt: string }[];
};

export type AdminForumPage = { items: Forum[]; page: number; hasMore: boolean };

export const MODERATION_REASON_MAX = 500;

const base = "/api/v1/community/admin" as const;

function query(params: Record<string, string | number | null | undefined>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== "") search.set(key, String(value));
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

export const communityAdminApi = {
  reportQueue(filter: { status?: ReportStatus; targetType?: ModerationTargetType | null; page?: number; size?: number }, signal?: AbortSignal) {
    return communityGet<AdminReportQueue>(`${base}/reports${query({ status: filter.status, targetType: filter.targetType, page: filter.page, size: filter.size })}`, signal);
  },
  target(targetType: ModerationTargetType, targetId: string, signal?: AbortSignal) {
    return communityGet<AdminTarget>(`${base}/targets/${targetType}/${targetId}`, signal);
  },
  moderate(targetType: ModerationTargetType, targetId: string, action: ModerationAction, reason: string) {
    return communitySend<AdminTarget>(`${base}/targets/${targetType}/${targetId}/actions`, "POST", { action, reason });
  },
  forums(filter: { status?: Forum["status"] | null; page?: number; size?: number }, signal?: AbortSignal) {
    return communityGet<AdminForumPage>(`${base}/forums${query({ status: filter.status, page: filter.page, size: filter.size })}`, signal);
  },
  moderateForum(forumId: string, action: "HIDE" | "RESTORE", reason: string) {
    return communitySend<Forum>(`${base}/forums/${forumId}/actions`, "POST", { action, reason });
  },
  /** Başlık/açıklama düzenleme mevcut moderatör ucudur (`PATCH /forums/{id}`); gizleme/açma gerekçeli uçtan yapılır. */
  updateForum(forumId: string, input: { title: string; description?: string }) {
    return communitySend<Forum>(`/api/v1/community/forums/${forumId}`, "PATCH", input);
  }
};
