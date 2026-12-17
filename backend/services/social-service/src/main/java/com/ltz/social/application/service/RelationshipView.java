package com.ltz.social.application.service;

import java.util.UUID;

import com.ltz.social.domain.enums.RelationshipStatus;

/** {@code requestId} yalnız bekleyen istek varsa doludur (kabul, ret ve iptal için gerekir). */
public record RelationshipView(UUID userId, RelationshipStatus status, UUID requestId) {
}
