package com.ltz.notification.application.service;

import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.ltz.notification.api.dto.response.NotificationPreferenceResponse;
import com.ltz.notification.application.port.CurrentUserPort;
import com.ltz.notification.domain.enums.NotificationChannel;
import com.ltz.notification.domain.enums.NotificationType;
import com.ltz.notification.domain.exception.InvalidRequestException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationPreferenceJdbcRepository;

/**
 * Kullanıcının uygulama içi bildirim tercihleri. Her bilinen tür listelenir; kayıt yoksa tür açıktır. Kapatılan tür
 * için yeni bildirim üretilmez (mevcut bildirimler silinmez).
 */
@Service
public class NotificationPreferenceService {

	private static final String CHANNEL = NotificationChannel.IN_APP.name();

	private final NotificationPreferenceJdbcRepository preferences;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public NotificationPreferenceService(NotificationPreferenceJdbcRepository preferences, CurrentUserPort currentUser,
			Clock clock) {
		this.preferences = preferences;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	public List<NotificationPreferenceResponse> list() {
		Map<String, Boolean> stored = preferences.find(currentUser.requireUserId(), CHANNEL);
		return Arrays.stream(NotificationType.values())
				.map(type -> new NotificationPreferenceResponse(type.name(), stored.getOrDefault(type.name(), true)))
				.toList();
	}

	public NotificationPreferenceResponse update(String type, boolean enabled) {
		UUID userId = currentUser.requireUserId();
		NotificationType known = NotificationType.parse(type)
				.orElseThrow(() -> new InvalidRequestException(InvalidRequestException.Code.UNKNOWN_NOTIFICATION_TYPE));
		preferences.upsert(userId, known.name(), CHANNEL, enabled, clock.instant());
		return new NotificationPreferenceResponse(known.name(), enabled);
	}
}
