package com.ltz.hardware.application.port;

import java.util.UUID;

/** Yorum moderasyonu yetkisi ({@code hardware:reviews:moderate}); moderatör kimliğini döner, yetkisizse reddeder. */
public interface HardwareReviewModerationAccess {
    String PERMISSION = "hardware:reviews:moderate";
    UUID requireModeratorId();
}
