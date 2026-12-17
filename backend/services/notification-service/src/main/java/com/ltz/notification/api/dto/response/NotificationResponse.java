package com.ltz.notification.api.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository.NotificationRow;

/**
 * Bildirim. Metin sunucuda üretilmez: istemci {@code type} ile çeviri anahtarını seçer, {@code params} ile doldurur ve
 * {@code target} ile ilgili sayfayı açar.
 */
public record NotificationResponse(UUID id, String type, Map<String, Object> params, Target target, boolean read,
		Instant createdAt) {

	/** Tıklanınca açılacak kaynak; yoksa null. */
	public record Target(String type, UUID id) {
	}

	public static NotificationResponse from(NotificationRow row) {
		Target target = row.targetType() == null ? null : new Target(row.targetType(), row.targetId());
		return new NotificationResponse(row.id(), row.type(), row.params(), target, row.readAt() != null,
				row.createdAt());
	}
}
