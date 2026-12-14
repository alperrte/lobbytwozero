package com.ltz.messaging.api.dto.response;

import java.util.List;
import java.util.UUID;

public record PresenceResponse(List<UUID> online) {
}
