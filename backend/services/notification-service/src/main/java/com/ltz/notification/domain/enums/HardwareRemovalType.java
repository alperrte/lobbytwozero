package com.ltz.notification.domain.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * Hardware'da moderasyonla kaldırılan içerik türleri. Sabit adı olay yükündeki {@code targetType} değeridir;
 * diğer alanlar oluşturulacak bildirimi tanımlar.
 */
public enum HardwareRemovalType {
    HARDWARE_REVIEW("HARDWARE_REVIEW_REMOVED", "notification.hardwareReviewRemoved", "HARDWARE_PRODUCT"),
    DEAL_POST("DEAL_POST_REMOVED", "notification.dealPostRemoved", "DEAL_LIST");

    private final String notificationType;
    private final String titleKey;
    private final String targetType;

    HardwareRemovalType(String notificationType, String titleKey, String targetType) {
        this.notificationType = notificationType;
        this.titleKey = titleKey;
        this.targetType = targetType;
    }

    public String notificationType() {
        return notificationType;
    }

    public String titleKey() {
        return titleKey;
    }

    public String targetType() {
        return targetType;
    }

    public static Optional<HardwareRemovalType> of(Object payloadTargetType) {
        return Arrays.stream(values()).filter(type -> type.name().equals(payloadTargetType)).findFirst();
    }

    public static boolean isRemovalNotification(String notificationType) {
        return Arrays.stream(values()).anyMatch(type -> type.notificationType.equals(notificationType));
    }
}
