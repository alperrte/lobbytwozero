package com.ltz.content.api.dto.request;

import com.ltz.content.domain.enums.VoteDirection;

import jakarta.validation.constraints.NotNull;

/** Oy verme/değiştirme isteği: {@code {"vote":"UP"}} veya {@code {"vote":"DOWN"}} (Community oy sözleşmesiyle aynı). */
public record VoteRequest(@NotNull VoteDirection vote) {
}
