package com.ltz.hardware.api.controller;

import com.ltz.hardware.api.dto.request.HardwareInternalEventRequest;
import com.ltz.hardware.api.dto.response.HardwareInternalEventResponse;
import com.ltz.hardware.application.service.HardwareModerationDecisionService;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.event.HardwareModerationEvent;
import com.ltz.hardware.domain.exception.HardwareUnsupportedEventException;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Yönetim servisinin moderasyon kararları. Çağıran kimliği ve kapsamı güvenlik yapılandırmasında denetlenir;
 * zarftaki üretici de aynı servis olmalıdır.
 */
@RestController
@RequiredArgsConstructor
public class HardwareInternalEventController {
    private static final int SUPPORTED_VERSION = 1;
    private final HardwareModerationDecisionService decisions;
    private final ObjectMapper mapper;

    @PostMapping("/internal/events")
    @Operation(summary = "HW-13/HW-14: ModerationActionTaken kararını idempotent uygular")
    public HardwareInternalEventResponse receive(@Valid @RequestBody HardwareInternalEventRequest request) {
        if (!HardwareModerationEvent.ADMIN_PRODUCER.equals(request.producer())) {
            throw new AccessDeniedException("Üretici uyuşmuyor");
        }
        if (!HardwareModerationEventType.ACTION_TAKEN.wireName().equals(request.eventType())
                || request.eventVersion() != SUPPORTED_VERSION) {
            throw new HardwareUnsupportedEventException();
        }
        return new HardwareInternalEventResponse(request.eventId(),
                decisions.apply(request.eventId(), decision(request)));
    }

    /** Eksik, fazla veya geçersiz alan 400 döner. */
    private HardwareModerationEvent.ActionTaken decision(HardwareInternalEventRequest request) {
        try {
            return mapper.treeToValue(request.payload(), HardwareModerationEvent.ActionTaken.class);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Karar yükü geçersiz", exception);
        }
    }
}
