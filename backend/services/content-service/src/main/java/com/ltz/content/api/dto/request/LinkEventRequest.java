package com.ltz.content.api.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Resmî duyurunun bağlanacağı event-service etkinliği. */
public record LinkEventRequest(@NotNull UUID eventId) {
}
