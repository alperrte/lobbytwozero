package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Servisler arası olay zarfı; {@code payload} olay türü doğrulandıktan sonra çözülür. */
public record HardwareInternalEventRequest(@NotNull UUID eventId, @NotBlank String eventType,
        @NotNull Integer eventVersion, @NotNull Instant occurredAt, @NotBlank String producer,
        @NotNull UUID aggregateId, @NotNull JsonNode payload) { }
