package com.ltz.content.api.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** {@code PUT /contents/{id}/event} gövdesi: resmî duyurunun bağlanacağı event-service etkinliği (yalnız ADMIN). */
public record LinkEventRequest(@NotNull UUID eventId) {
}
