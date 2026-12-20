package com.ltz.hardware.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/** Moderatöre dönen rapor; {@code reason} ve {@code status} enum adlarıdır. */
public record HardwareModerationReportResponse(UUID id, UUID reporterId, String reason, String details, String status,
        Instant createdAt) { }
