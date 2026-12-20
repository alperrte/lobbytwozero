package com.ltz.content.api.dto.request;

import java.util.UUID;

/**
 * {@code POST /internal/v1/game-identity/operations/{operationId}/prepare} gövdesi; {@code kind} REASSIGN ya da SPLIT.
 * Alanlar bilerek bean doğrulamasız ve {@code Integer}'dır: eksik/bozuk değer sözleşmedeki kodlu
 * {@code INVALID_GAME_IDENTITY_OPERATION} yanıtına çevrilebilsin diye servis katmanında doğrulanır.
 */
public record GameIdentityOperationRequest(Integer contractVersion, String kind, UUID sourceGameId, UUID targetGameId) { }
