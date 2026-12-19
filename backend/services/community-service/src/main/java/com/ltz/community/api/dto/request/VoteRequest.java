package com.ltz.community.api.dto.request;

import jakarta.validation.constraints.NotNull;

import com.ltz.community.domain.enums.PostVote;

/** Oy verme/değiştirme isteği: {@code {"vote":"UP"}} veya {@code {"vote":"DOWN"}}. */
public record VoteRequest(@NotNull PostVote vote) {
}
