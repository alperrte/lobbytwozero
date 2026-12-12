package com.ltz.event.api.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Oy (EVT-20). Oy veren yalnız doğrulanmış token'dan alınır. */
public record PollVoteRequest(@NotNull UUID optionId) {
}
