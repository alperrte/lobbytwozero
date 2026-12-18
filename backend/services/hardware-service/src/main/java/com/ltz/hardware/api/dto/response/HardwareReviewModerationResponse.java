package com.ltz.hardware.api.dto.response;

import java.util.UUID;

/**
 * Moderasyon sonucu; bildirim olayı henüz teslim edilmediği için {@code notificationDeliveryStatus} NOT_DELIVERED
 * döner.
 */
public record HardwareReviewModerationResponse(HardwareReviewResponse review, UUID noticeEventId,
        String notificationDeliveryStatus) { }
