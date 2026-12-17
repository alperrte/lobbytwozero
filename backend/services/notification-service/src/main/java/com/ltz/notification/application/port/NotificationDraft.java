package com.ltz.notification.application.port;

import java.util.Map;
import java.util.UUID;

import com.ltz.notification.domain.enums.NotificationTargetType;
import com.ltz.notification.domain.enums.NotificationType;

/**
 * Bir alıcı için üretilecek bildirim. {@code params} yalnız şablon değişkenleridir (metin değil); {@code target}
 * tıklanınca açılacak kaynaktır.
 */
public record NotificationDraft(UUID userId, NotificationType type, Map<String, Object> params,
		NotificationTargetType targetType, UUID targetId) {
}
