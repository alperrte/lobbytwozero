package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** {@code parentId} isteğe bağlıdır; yanıtlar kök yorumun bir alt seviyesiyle sınırlıdır. */
public record CreateDealCommentRequest(@NotBlank @Size(max = 2000) String body, UUID parentId) { }
