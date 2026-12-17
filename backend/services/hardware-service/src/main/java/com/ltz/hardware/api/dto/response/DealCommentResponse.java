package com.ltz.hardware.api.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Silinmiş veya gizlenmiş yorum (yanıtı olan kök yorum listede kalır) {@code deleted=true}, boş gövde ve boş
 * {@code authorId} ile döner; böylece kaldırılan yorumun yazarı sızmaz.
 */
public record DealCommentResponse(UUID id, UUID parentId, UUID authorId, String body, boolean deleted, boolean mine,
        Long version, Instant createdAt, List<DealCommentResponse> replies) { }
