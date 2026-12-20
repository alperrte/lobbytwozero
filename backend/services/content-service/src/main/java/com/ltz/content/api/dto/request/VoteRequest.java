package com.ltz.content.api.dto.request;

import com.ltz.content.domain.enums.VoteDirection;

import jakarta.validation.constraints.NotNull;

/**
 * {@code PUT /contents/{id}/vote} gövdesi: {@code {"vote":"UP"}} veya {@code {"vote":"DOWN"}} (Community oy sözleşmesiyle
 * aynı).
 */
public record VoteRequest(@NotNull VoteDirection vote) {
}
