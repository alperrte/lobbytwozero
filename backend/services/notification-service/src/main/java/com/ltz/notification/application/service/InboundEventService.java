package com.ltz.notification.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.notification.application.port.InboundEvent;
import com.ltz.notification.application.port.InboundEventTranslator;
import com.ltz.notification.application.port.InboxPort;
import com.ltz.notification.application.port.NotificationDraft;
import com.ltz.notification.domain.enums.NotificationChannel;
import com.ltz.notification.domain.exception.InvalidInboundEventException;
import com.ltz.notification.domain.exception.UnsupportedInboundEventException;
import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository;
import com.ltz.notification.infrastructure.persistence.repository.NotificationJdbcRepository.NewNotifications;
import com.ltz.notification.infrastructure.persistence.repository.NotificationPreferenceJdbcRepository;

/**
 * Diğer servislerin {@code POST /internal/events} ile ilettiği olayları bildirime çevirir (docs/architecture.md §6.2).
 * Akış her üretici için aynıdır: olay türünün çeviricisi bulunur; tür ya da sürüm için çevirici yoksa olay alınmış
 * sayılmaz (422, inbox'a yazılmaz): Notification'a yalnız bildirim için olay gönderme izni olan servisler erişebildiği
 * için desteklenmeyen olay "ilgisiz" değil "henüz çevrilemeyen" olaydır ve sessizce kaybolmamalıdır. Üretici olay
 * türünün sahibi değilse 400. Yük, inbox kaydından ÖNCE
 * çevrilir; geçersiz olay "işlendi" diye kaydedilmez. Ardından aynı transaction'da: inbox tekilleştirmesi, kullanıcı
 * tercihi filtresi ve alıcı başına tekil bildirim kaydı. Transaction geri alınırsa hiçbiri kalmaz; üretici yeniden
 * gönderdiğinde olay baştan işlenir.
 */
@Service
public class InboundEventService {

	/** Olay sonucu (alıcı sözleşmesi). */
	public enum Outcome {
		PROCESSED,
		DUPLICATE
	}

	private final Map<String, InboundEventTranslator> translators = new HashMap<>();
	private final InboxPort inbox;
	private final NotificationJdbcRepository notifications;
	private final NotificationPreferenceJdbcRepository preferences;
	private final Clock clock;

	public InboundEventService(List<InboundEventTranslator> translators, InboxPort inbox,
			NotificationJdbcRepository notifications, NotificationPreferenceJdbcRepository preferences, Clock clock) {
		for (InboundEventTranslator translator : translators) {
			for (String eventType : translator.eventTypes()) {
				if (this.translators.put(eventType, translator) != null) {
					throw new IllegalStateException("Two translators claim event type " + eventType);
				}
			}
		}
		this.inbox = inbox;
		this.notifications = notifications;
		this.preferences = preferences;
		this.clock = clock;
	}

	@Transactional
	public Outcome handle(InboundEvent event) {
		InboundEventTranslator translator = translators.get(event.eventType());
		if (translator == null) {
			throw new UnsupportedInboundEventException("This event type is not supported yet.");
		}
		if (!translator.producer().equals(event.producer())) {
			throw new InvalidInboundEventException("The producer is not allowed to publish this event type.");
		}
		if (!translator.supportsVersion(event.eventType(), event.eventVersion())) {
			throw new UnsupportedInboundEventException("This event version is not supported yet.");
		}
		Instant now = clock.instant();
		List<NotificationDraft> drafts = translator.translate(event, now);
		if (!inbox.markProcessed(event.eventId(), event.eventType(), event.producer())) {
			return Outcome.DUPLICATE;
		}
		store(event.eventId(), drafts, now);
		return Outcome.PROCESSED;
	}

	/** Aynı tür/parametre/hedefe sahip taslaklar tek sorguda yazılır; tercihini kapatmış kullanıcı atlanır. */
	private void store(UUID sourceEventId, List<NotificationDraft> drafts, Instant now) {
		Map<NotificationDraft, Set<UUID>> groups = new LinkedHashMap<>();
		for (NotificationDraft draft : drafts) {
			NotificationDraft key = new NotificationDraft(null, draft.type(), draft.params(), draft.targetType(),
					draft.targetId());
			groups.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(draft.userId());
		}
		groups.forEach((group, recipients) -> {
			recipients.removeAll(preferences.disabledUsers(recipients, group.type().name(),
					NotificationChannel.IN_APP.name()));
			notifications.insert(new NewNotifications(recipients, group.type().name(), group.type().titleKey(),
					group.params(), group.targetType() == null ? null : group.targetType().name(), group.targetId(),
					sourceEventId), now);
		});
	}
}
