package com.ltz.admin.domain.enums;

import java.util.Arrays;
import java.util.Optional;

/** {@code /internal/events} ucunun kabul ettiği olay türleri. */
public enum ModerationEventType {
    CONTENT_REPORTED("ContentReported"),
    DECISION_APPLIED("ModerationDecisionApplied");

    private final String wireName;

    ModerationEventType(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public static Optional<ModerationEventType> of(String wireName) {
        return Arrays.stream(values()).filter(type -> type.wireName.equals(wireName)).findFirst();
    }
}
