package com.ltz.hardware.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A removed root comment that still has replies is returned with deleted=true and a null body. */
public record DealCommentResponse(UUID id, UUID parentId, String body, boolean deleted, boolean mine,
        Long version, Instant createdAt, List<DealCommentResponse> replies) { }
