package com.ltz.notification.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** {@code nextCursor} son sayfada gövdede yer almaz. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificationPageResponse(List<Item> items, String nextCursor) {

    public record Item(UUID id, String type, UUID subjectId, String conversationType, UUID actorId, int count,
                       boolean read, Instant createdAt, Instant updatedAt) {
    }
}
