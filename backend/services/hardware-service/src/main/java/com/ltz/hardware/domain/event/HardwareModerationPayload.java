package com.ltz.hardware.domain.event;

import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import java.util.UUID;

/** Her moderasyon olay yükünün taşıdığı hedef; outbox'ın aggregate alanları bundan türetilir. */
public interface HardwareModerationPayload {
    HardwareModerationTargetType targetType();

    UUID targetId();
}
