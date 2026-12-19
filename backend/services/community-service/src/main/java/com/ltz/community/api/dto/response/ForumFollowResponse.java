package com.ltz.community.api.dto.response;

import java.util.UUID;

/** Takip/takibi bırakma sonucu: çağıranın güncel takip durumu ve forumun güncel takipçi sayısı. */
public record ForumFollowResponse(UUID forumId, boolean following, long followerCount) {
}
