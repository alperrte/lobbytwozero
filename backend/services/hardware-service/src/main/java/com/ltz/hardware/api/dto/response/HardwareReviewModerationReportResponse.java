package com.ltz.hardware.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * İnceleme moderasyon detayındaki rapor öğesi. {@code reviewId}, {@code outboxStatus} ve {@code deliveryStatus}
 * eski sözleşmedeki anlamlarıyla korunur (geriye uyumluluk); {@code reporterId} ve {@code status} (rapor durumu,
 * enum adı) HW-13 ile eklendi. {@code reason} enum adıdır.
 */
public record HardwareReviewModerationReportResponse(UUID id, UUID reviewId, UUID reporterId, String reason,
        String details, String status, Instant createdAt, String outboxStatus, String deliveryStatus) { }
