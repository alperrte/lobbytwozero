package com.ltz.performance.api.dto.request;

import java.util.UUID;

/** {@code POST /internal/v1/game-identity/operations/{operationId}/finalize} gövdesi; {@code decision} COMMITTED veya ABORTED. */
public record GameIdentityFinalizeRequest(Integer contractVersion, String kind, UUID sourceGameId, UUID targetGameId,
        String decision, Integer decisionVersion) { }
