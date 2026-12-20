import type { Forum, ReportReason } from "../types/community.types";
import { communityGet, communitySend } from "./community-http";

/**
 * Ortak yönetim panelinin Community bölümü için istemci (`/api/v1/community/admin/**`): raporlanan içeriğin moderatör
 * görünümü (salt okunur) ve forum yönetimi. Rapor kararları Admin Service'in moderasyon kuyruğunda verilir. Yetki kararı
 * Community sunucusundadır (MODERATOR veya ADMIN; diğerleri 403). Yanıtlar raporlayanın ve moderatörün kimliğini taşımaz.
 */
export type ModerationTargetType = "POST" | "COMMENT";
export type ModerationAction = "HIDE" | "RESTORE" | "REMOVE" | "DISMISS";
export type ReportStatus = "OPEN" | "RESOLVED" | "DISMISSED";
export type ContentStatus = "VISIBLE" | "HIDDEN" | "DELETED";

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

/** Moderasyon gerekçesinin en çok karakter sayısı (forumu gizleme/açma gerekçesi). */
export const MODERATION_REASON_MAX = 500;

const base = "/api/v1/community/admin" as const;

/** Boş olmayan değerlerden `?a=b` sorgusu kurar; hiç değer yoksa boş metin döner. */
function query(params: Record<string, string | number | null | undefined>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== "") search.set(key, String(value));
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

/** Yönetim paneli istemcisi: rapor hedefi görünümü ve forum yönetimi. */
export const communityAdminApi = {
  /** Raporlanan gönderi/yorumun moderatör görünümü (içerik, raporlar, geçmiş). */
  target(targetType: ModerationTargetType, targetId: string, signal?: AbortSignal) {
    return communityGet<AdminTarget>(`${base}/targets/${targetType}/${targetId}`, signal);
  },
  /** Forum yönetim listesi (sayfa numaralı); `status` ile yayında/gizli süzülür. */
  forums(filter: { status?: Forum["status"] | null; page?: number; size?: number }, signal?: AbortSignal) {
    return communityGet<AdminForumPage>(`${base}/forums${query({ status: filter.status, page: filter.page, size: filter.size })}`, signal);
  },
  /** Forumu gizler ya da yeniden açar; gerekçe zorunludur ve işlem geçmişine yazılır. */
  moderateForum(forumId: string, action: "HIDE" | "RESTORE", reason: string) {
    return communitySend<Forum>(`${base}/forums/${forumId}/actions`, "POST", { action, reason });
  },
  /** Başlık/açıklama düzenleme mevcut moderatör ucudur (`PATCH /forums/{id}`); gizleme/açma gerekçeli uçtan yapılır. */
  updateForum(forumId: string, input: { title: string; description?: string }) {
    return communitySend<Forum>(`/api/v1/community/forums/${forumId}`, "PATCH", input);
  }
};
