package com.ltz.social.api.dto.response;

import java.util.UUID;

import com.ltz.social.application.service.RelationshipView;
import com.ltz.social.domain.enums.RelationshipStatus;

/** Bir hesapla ilişkin; {@code requestId} yalnız bekleyen istek varsa dolu. */
public record RelationshipResponse(UUID userId, RelationshipStatus status, UUID requestId) {

    public static RelationshipResponse from(RelationshipView view) {
        return new RelationshipResponse(view.userId(), view.status(), view.requestId());
    }
}
