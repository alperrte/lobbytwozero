package com.ltz.community.api.dto.response;

import java.util.List;

public record AdminForumPageResponse(List<ForumResponse> items, int page, boolean hasMore) {
}
