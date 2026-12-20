package com.ltz.content.api.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** {@code PUT /contents/{id}/game} gövdesi: içeriği LTZ oyun kataloğundaki bir oyuna bağlar; oyun game-service'te doğrulanır. */
public record LinkGameRequest(@NotNull UUID gameId) {
}
