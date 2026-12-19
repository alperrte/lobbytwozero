package com.ltz.community.api.dto.response;

import java.util.UUID;

/** Gönderi kartında forum konusunun bağlı olduğu forum: ad ve forum sayfası bağlantısı için yeterli alanlar. */
public record ForumSummaryResponse(UUID id, String slug, String title, UUID gameId) {
}
