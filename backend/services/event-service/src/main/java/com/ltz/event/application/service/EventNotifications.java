package com.ltz.event.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.ltz.event.application.port.DomainEventPublisher;
import com.ltz.event.domain.entity.Event;
import com.ltz.event.infrastructure.persistence.repository.EventNotificationStore;

/**
 * Event → Notification olaylarını (docs/architecture.md §6.3) üretir: {@code EventReminderDue} (NOT-EVT-01),
 * {@code EventCancelled} (NOT-EVT-02), {@code EventUpdated} (NOT-EVT-03), hepsi sürüm 1. Alıcılar her zaman o anki
 * GEÇERLİ (ACTIVE) katılımcılardır; işlemi yapan kullanıcı alıcı değildir. Alıcı listesi parti başına
 * {@code max-recipients} ile sınırlanır; büyük etkinlik birden fazla olaya bölünür. Olaylar çağıranın transaction'ına
 * yazılır (outbox): iş işlemi geri alınırsa bildirim de üretilmez.
 */
@Service
public class EventNotifications {

	static final String AGGREGATE_TYPE = "Event";
	static final String REMINDER_DUE = "EventReminderDue";
	static final String CANCELLED = "EventCancelled";
	static final String UPDATED = "EventUpdated";

	private final DomainEventPublisher publisher;
	private final EventNotificationStore store;
	private final int maxRecipients;

	public EventNotifications(DomainEventPublisher publisher, EventNotificationStore store,
			@Value("${ltz.event.notifications.max-recipients:500}") int maxRecipients) {
		this.publisher = publisher;
		this.store = store;
		this.maxRecipients = maxRecipients;
	}

	/** NOT-EVT-02: iptal ANINDAKİ geçerli katılımcılar; toplu iptalden önce çağrılmalıdır. */
	public void eventCancelled(Event event, UUID actorId, Instant now) {
		List<UUID> recipients = recipientsExcept(event.getId(), actorId);
		for (List<UUID> chunk : chunks(recipients)) {
			Map<String, Object> payload = base(event.getId(), event.getTitle(), actorId, chunk);
			publisher.publish(AGGREGATE_TYPE, event.getId(), CANCELLED, payload, now);
		}
	}

	/** NOT-EVT-03: yalnız gerçek alan değişikliğinde, tek kayıt için tek olay (değişen alanlar birlikte). */
	public void eventUpdated(Event event, Set<String> changedFields, UUID actorId, Instant now) {
		if (changedFields.isEmpty()) {
			return;
		}
		List<UUID> recipients = recipientsExcept(event.getId(), actorId);
		for (List<UUID> chunk : chunks(recipients)) {
			Map<String, Object> payload = base(event.getId(), event.getTitle(), actorId, chunk);
			payload.put("changedFields", List.copyOf(changedFields));
			payload.put("startsAt", event.getStartsAt().toString());
			payload.put("endsAt", event.getEndsAt().toString());
			publisher.publish(AGGREGATE_TYPE, event.getId(), UPDATED, payload, now);
		}
	}

	/** NOT-EVT-01: bir etkinliğin aynı başlangıç zamanı için hatırlatma alıcıları. */
	public void reminderDue(UUID eventId, String title, Instant startsAt, List<UUID> recipients, Instant now) {
		for (List<UUID> chunk : chunks(recipients)) {
			Map<String, Object> payload = base(eventId, title, null, chunk);
			payload.put("startsAt", startsAt.toString());
			publisher.publish(AGGREGATE_TYPE, eventId, REMINDER_DUE, payload, now);
		}
	}

	/** İşlemi yapan kişiyi etkin katılımcıların bildirim listesinden çıkarır. */
	private List<UUID> recipientsExcept(UUID eventId, UUID actorId) {
		List<UUID> recipients = new ArrayList<>(store.activeParticipants(eventId));
		recipients.remove(actorId);
		return recipients;
	}

	/** Alıcı listesini yapılandırılan ileti başına üst sınıra göre böler. */
	private List<List<UUID>> chunks(List<UUID> recipients) {
		List<List<UUID>> chunks = new ArrayList<>();
		for (int start = 0; start < recipients.size(); start += maxRecipients) {
			chunks.add(recipients.subList(start, Math.min(recipients.size(), start + maxRecipients)));
		}
		return chunks;
	}

	/** Ortak bildirim alanlarını hazırlar. Sistem kaynaklı iletilerde işlemi yapan kullanıcı bulunmaz. */
	private static Map<String, Object> base(UUID eventId, String title, UUID actorId, List<UUID> recipients) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("eventId", eventId.toString());
		payload.put("title", title);
		if (actorId != null) {
			payload.put("actorId", actorId.toString());
		}
		payload.put("recipientIds", recipients.stream().map(UUID::toString).toList());
		return payload;
	}
}
