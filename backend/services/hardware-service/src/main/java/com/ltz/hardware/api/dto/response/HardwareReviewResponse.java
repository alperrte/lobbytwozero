package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.HardwareReviewStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Yorum yanıtı. Yorum, yazar kitlesi kararından geçtikten sonra döner; moderasyon yanıtlarında authorId her
 * zaman null'dır. product yalnız "kendi yorumlarım" listesinde dolar, diğer yanıtlarda null kalır.
 */
public record HardwareReviewResponse(UUID id, UUID productId, UUID authorId, String body, BigDecimal rating,
        HardwareReviewStatus status, long version, boolean ownedByActor, Instant createdAt, Instant updatedAt,
        ReviewProductSummary product) { }
