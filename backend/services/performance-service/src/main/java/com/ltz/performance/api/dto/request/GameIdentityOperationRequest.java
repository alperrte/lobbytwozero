package com.ltz.performance.api.dto.request;

import java.util.UUID;

/** {@code POST /internal/v1/game-identity/operations/{operationId}/prepare} gövdesi. */
public record GameIdentityOperationRequest(Integer contractVersion, String kind, UUID sourceGameId, UUID targetGameId) { }
