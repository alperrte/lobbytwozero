package com.ltz.admin.domain.enums;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Vaka açabilen üretici servisler. Her servis yalnız kendi hedef türleri ve olayları için kabul edilir; karar da aynı
 * servise teslim edilir. {@link #service()} hem olaydaki {@code producer} hem {@code source_service} hem de servis
 * token'ının hedef kitlesidir.
 */
public enum ModerationSource {
    COMMUNITY("community-service", Set.of(TargetType.POST, TargetType.COMMENT),
            Set.of(ModerationEventType.CONTENT_REPORTED)),
    CONTENT("content-service", Set.of(TargetType.NEWS, TargetType.NEWS_COMMENT),
            Set.of(ModerationEventType.CONTENT_REPORTED)),
    HARDWARE("hardware-service", Set.of(TargetType.HARDWARE_REVIEW, TargetType.DEAL_POST),
            Set.of(ModerationEventType.CONTENT_REPORTED, ModerationEventType.DECISION_APPLIED));

    private final String service;
    private final Set<TargetType> targetTypes;
    private final Set<ModerationEventType> eventTypes;

    ModerationSource(String service, Set<TargetType> targetTypes, Set<ModerationEventType> eventTypes) {
        this.service = service;
        this.targetTypes = targetTypes;
        this.eventTypes = eventTypes;
    }

    public String service() {
        return service;
    }

    public boolean supports(ModerationEventType eventType) {
        return eventTypes.contains(eventType);
    }

    /** Bu servise ait hedef türü; bilinmeyen ya da başka servise ait ad boş döner. */
    public Optional<TargetType> targetType(String name) {
        return targetTypes.stream().filter(type -> type.name().equals(name)).findFirst();
    }

    public static Optional<ModerationSource> of(String service) {
        return Arrays.stream(values()).filter(source -> source.service.equals(service)).findFirst();
    }
}
