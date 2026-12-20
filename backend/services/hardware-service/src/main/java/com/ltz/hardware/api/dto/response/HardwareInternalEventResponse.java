package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.HardwareInboxOutcome;
import java.util.UUID;

/** Olay teslim onayı. */
public record HardwareInternalEventResponse(UUID eventId, HardwareInboxOutcome outcome) { }
