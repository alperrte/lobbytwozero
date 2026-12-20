package com.ltz.hardware.domain.enums;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Moderasyon olay türleri ve sözleşmedeki adları. ACTION_TAKEN yalnız yönetim servisinden gelir; diğerleri
 * outbox üzerinden gönderilir.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum HardwareModerationEventType {
    CONTENT_REPORTED("ContentReported"),
    CONTENT_REMOVED("ContentRemoved"),
    DECISION_APPLIED("ModerationDecisionApplied"),
    ACTION_TAKEN("ModerationActionTaken");

    private final String wireName;

    /** Outbox satırındaki ada karşılık gelen tür; bilinmeyen ad reddedilir. */
    public static HardwareModerationEventType fromWireName(String name) {
        return Arrays.stream(values()).filter(type -> type.wireName.equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Bilinmeyen olay türü"));
    }
}
