package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** parentId is optional; replies are limited to one level below a root comment. */
public record CreateDealCommentRequest(@NotBlank @Size(max = 2000) String body, UUID parentId) { }
