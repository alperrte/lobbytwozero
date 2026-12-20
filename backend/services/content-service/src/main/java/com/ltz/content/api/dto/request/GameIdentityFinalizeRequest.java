package com.ltz.content.api.dto.request;

import java.util.UUID;

/**
 * {@code POST /internal/v1/game-identity/operations/{operationId}/finalize} gövdesi; {@code decision} COMMITTED veya ABORTED.
 * Alanlar bilerek bean doğrulamasız ve {@code Integer}'dır: eksik/bozuk değer 400 yerine sözleşmedeki kodlu
 * {@code INVALID_GAME_IDENTITY_OPERATION} ProblemDetail'ine çevrilebilsin diye servis katmanında doğrulanır.
 */
public record GameIdentityFinalizeRequest(Integer contractVersion, String kind, UUID sourceGameId, UUID targetGameId,
		String decision, Integer decisionVersion) { }
