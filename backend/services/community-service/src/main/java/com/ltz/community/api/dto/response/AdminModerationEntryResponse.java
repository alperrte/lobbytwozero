package com.ltz.community.api.dto.response;

import java.time.Instant;

import com.ltz.community.domain.enums.ModerationAction;

/** Denetim kaydından moderasyon geçmişi satırı; işlemi yapanın kimliği yanıta yazılmaz. */
public record AdminModerationEntryResponse(ModerationAction action, String reason, Instant createdAt) {
}
