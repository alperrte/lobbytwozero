package com.ltz.notification.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ltz.notification.application.port.InboundEvent;
import com.ltz.notification.application.port.NotificationDraft;
import com.ltz.notification.domain.enums.NotificationTargetType;
import com.ltz.notification.domain.enums.NotificationType;
import com.ltz.notification.domain.exception.InvalidInboundEventException;

class EventNotificationTranslatorTest {

	private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
	private static final UUID EVENT = UUID.fromString("0198a3c2-0000-7000-8000-0000000000e1");
	private static final UUID USER = UUID.fromString("0198a3c2-0000-7000-8000-000000000001");

	private final EventNotificationTranslator translator = new EventNotificationTranslator(500);

	@Test
	void declaresEventServiceContract() {
		assertEquals("event-service", translator.producer());
		assertEquals(3, translator.eventTypes().size());
		assertTrue(translator.supportsVersion("EventCancelled", 1));
		assertEquals(false, translator.supportsVersion("EventCancelled", 2));
	}

	@Test
	void remainingMinutesAreRoundedUpAndCappedAtThreeHours() {
		assertEquals(180, EventNotificationTranslator.minutesUntil(NOW, NOW.plusSeconds(3 * 3600 + 30)));
		assertEquals(180, EventNotificationTranslator.minutesUntil(NOW, NOW.plusSeconds(3 * 3600)));
		assertEquals(80, EventNotificationTranslator.minutesUntil(NOW, NOW.plusSeconds(79 * 60 + 1)));
		assertEquals(1, EventNotificationTranslator.minutesUntil(NOW, NOW.plusSeconds(1)));
	}

	@Test
	void reminderTargetsEventAndUsesDeliveryTime() {
		Map<String, Object> payload = base();
		payload.put("startsAt", NOW.plusSeconds(3600).toString());
		List<NotificationDraft> drafts = translator.translate(event("EventReminderDue", payload), NOW);
		assertEquals(1, drafts.size());
		NotificationDraft draft = drafts.getFirst();
		assertEquals(NotificationType.EVENT_REMINDER, draft.type());
		assertEquals(NotificationTargetType.EVENT, draft.targetType());
		assertEquals(EVENT, draft.targetId());
		assertEquals(60L, draft.params().get("minutesUntilStart"));
	}

	@Test
	void updateRejectsUnknownOrMissingChangedFields() {
		Map<String, Object> payload = base();
		payload.put("changedFields", List.of("organizer"));
		assertRejected("EventUpdated", payload);
		payload.put("changedFields", List.of());
		assertRejected("EventUpdated", payload);
		payload.put("changedFields", List.of("endsAt"));
		payload.put("startsAt", "not-a-date");
		assertRejected("EventUpdated", payload);
	}

	@Test
	void rejectsMalformedIdentifiersAndTitles() {
		Map<String, Object> payload = base();
		payload.put("recipientIds", List.of("not-a-uuid"));
		assertRejected("EventCancelled", payload);
		payload.put("recipientIds", "single");
		assertRejected("EventCancelled", payload);
		Map<String, Object> longTitle = base();
		longTitle.put("title", "x".repeat(121));
		assertRejected("EventCancelled", longTitle);
		Map<String, Object> badActor = base();
		badActor.put("actorId", 42);
		assertRejected("EventCancelled", badActor);
		assertRejected("EventStarted", base());
	}

	private void assertRejected(String type, Map<String, Object> payload) {
		InboundEvent inbound = event(type, payload);
		assertThrows(InvalidInboundEventException.class, () -> translator.translate(inbound, NOW));
	}

	private static Map<String, Object> base() {
		Map<String, Object> payload = new HashMap<>();
		payload.put("eventId", EVENT.toString());
		payload.put("title", "  Turnuva  ");
		payload.put("recipientIds", List.of(USER.toString()));
		return payload;
	}

	private static InboundEvent event(String type, Map<String, Object> payload) {
		return new InboundEvent(UUID.randomUUID(), type, 1, NOW, "event-service", EVENT, payload);
	}
}
