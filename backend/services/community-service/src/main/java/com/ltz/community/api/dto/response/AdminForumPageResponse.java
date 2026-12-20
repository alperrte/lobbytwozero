package com.ltz.community.api.dto.response;

import java.util.List;

/** Yönetim paneli forum sayfası: sıfır tabanlı sayfa numarası ve devamının olup olmadığı ({@code hasMore}). */
public record AdminForumPageResponse(List<ForumResponse> items, int page, boolean hasMore) {
}
