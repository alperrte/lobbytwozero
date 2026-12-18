package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.DealVoteDirection;

/** {@code voted} yalnız olumlu oyda true'dur; kullanıcının oyu yoksa {@code viewerVote} null'dır. */
public record DealVoteResponse(boolean voted, int upvoteCount, int downvoteCount, DealVoteDirection viewerVote) { }
