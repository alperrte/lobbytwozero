package com.ltz.notification.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository;
import com.ltz.notification.infrastructure.persistence.repository.NotificationPreferenceJdbcRepository;

/**
 * Auth'un hesap silme saga'sı (D4): kullanıcının bildirimleri ve tercihleri kalıcı olarak silinir. Tekrar çağrı
 * zararsızdır. Inbox kayıtları kişisel veri taşımaz (yalnız olay kimliği/türü) ve saklama süresiyle temizlenir.
 */
@Service
public class AccountErasureService {

	private final NotificationJdbcRepository notifications;
	private final NotificationPreferenceJdbcRepository preferences;

	public AccountErasureService(NotificationJdbcRepository notifications,
			NotificationPreferenceJdbcRepository preferences) {
		this.notifications = notifications;
		this.preferences = preferences;
	}

	@Transactional
	public void erase(UUID accountId) {
		notifications.deleteByUser(accountId);
		preferences.deleteByUser(accountId);
	}
}
