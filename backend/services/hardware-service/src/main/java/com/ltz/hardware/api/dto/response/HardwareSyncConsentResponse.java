package com.ltz.hardware.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/** Senkronizasyon izni durumu; kayıt yoksa durum NOT_GRANTED'dır. */
public record HardwareSyncConsentResponse(long profileVersion, String status, UUID deviceId,
        UUID generation, Instant grantedAt, Instant revokedAt, long lastSequence,
        Instant lastCapturedAt, Instant lastSyncedAt) { }
