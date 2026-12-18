package com.ltz.community.api.dto.response;

import java.util.UUID;

import com.ltz.community.domain.enums.PostVote;

/**
 * Oy işleminin sonucu. {@code myVote}: çağıranın güncel oyu (yoksa null). {@code likeCount}: yukarı oy sayısı (eski
 * "beğeni" sayacıyla aynı alan), {@code downvoteCount}: aşağı oy sayısı.
 */
public record VoteStateResponse(UUID postId, PostVote myVote, int likeCount, int downvoteCount) {
}
