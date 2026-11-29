package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealVoteDirection;

/** {@code voted} is true only for an upvote; {@code viewerVote} is null when the viewer has no vote. */
public record DealVoteResponse(boolean voted, int upvoteCount, int downvoteCount, DealVoteDirection viewerVote) { }
