package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareDealComment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** {@code parentId} isteğe bağlıdır; yanıtlar kök yorumun bir alt seviyesiyle sınırlıdır. */
public record CreateDealCommentRequest(@NotBlank @Size(max = HardwareDealComment.BODY_MAX_LENGTH) String body,
        UUID parentId) { }
