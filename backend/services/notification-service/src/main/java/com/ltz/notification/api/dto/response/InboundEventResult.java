package com.ltz.notification.api.dto.response;

import java.util.UUID;

import com.ltz.notification.application.service.InboundEventService.Outcome;

/** Olay alım sonucu: PROCESSED veya DUPLICATE; ikisi de 200 döner. Desteklenmeyen olay 422'dir. */
public record InboundEventResult(UUID eventId, Outcome outcome) {
}
