package com.ltz.content.api.dto.response;

import java.util.UUID;

import com.ltz.content.domain.enums.VoteDirection;

/**
 * {@code PUT/DELETE /contents/{id}/vote} yanıtı: oy işleminin sonucu. {@code myVote}: çağıranın güncel oyu (yoksa null);
 * {@code score} = yukarı − aşağı oy.
 */
public record VoteStateResponse(UUID contentId, VoteDirection myVote, int upvoteCount, int downvoteCount, int score) {
}
