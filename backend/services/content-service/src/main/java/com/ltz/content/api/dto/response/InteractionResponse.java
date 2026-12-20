package com.ltz.content.api.dto.response;

import com.ltz.content.domain.enums.VoteDirection;

/**
 * Haberin etkileşim özeti (V200): yukarı/aşağı oy sayıları, skor (yukarı − aşağı), görünür yorum sayısı ve çağıranın oyu
 * ({@code myVote}; misafirde ya da oy yoksa null).
 */
public record InteractionResponse(int upvoteCount, int downvoteCount, int score, int commentCount, VoteDirection myVote) {

	public static final InteractionResponse NONE = new InteractionResponse(0, 0, 0, 0, null);
}
