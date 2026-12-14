package com.ltz.social.api.dto.response;

import java.util.List;
import java.util.UUID;

/** Sorulanlardan arkadaş olanlar. */
public record FriendsCheckResponse(List<UUID> friendIds) {
}
