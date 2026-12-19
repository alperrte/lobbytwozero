import { ApiHttpError } from "@/shared/lib/api/client";
import type { CommentView } from "../types/community.types";
import { fetchComment } from "./community-api";
import { statusOf } from "./community-errors";

/** Yanıt zincirinde en çok bu kadar üst yorum okunur (derin zincirde istek sayısı sınırlı kalır). */
export const MAX_CHAIN = 8;

/** Bildirimden gelen yorum bağlantısı: \`/community/posts/{postId}?comment={commentId}\`. */
export function commentHref(postId: string, commentId: string) {
  return { pathname: "/community/posts/[postId]", params: { postId }, query: { comment: commentId } } as const;
}

/**
 * Hedef yorum ve (yanıtsa) üst yorum zinciri, kökten hedefe sıralı. Yorum bu gönderiye ait değilse bulunamadı (404) sayılır;
 * erişim kararı sunucudadır (gizli/engelli/erişilemeyen içerik 404 döner). Üst yorumlardan biri artık görüntülenemiyorsa
 * zincir oradan başlar; hedef yine gösterilir.
 */
export async function loadCommentChain(postId: string, commentId: string, signal?: AbortSignal): Promise<CommentView[]> {
  const target = await fetchComment(commentId, signal);
  if (target.postId !== postId) throw new ApiHttpError(404);
  const chain = [target];
  let parentId = target.parentCommentId;
  while (parentId && chain.length < MAX_CHAIN) {
    try {
      const parent = await fetchComment(parentId, signal);
      chain.unshift(parent);
      parentId = parent.parentCommentId;
    } catch (error) {
      if (statusOf(error) !== 404) throw error;
      break;
    }
  }
  return chain;
}
