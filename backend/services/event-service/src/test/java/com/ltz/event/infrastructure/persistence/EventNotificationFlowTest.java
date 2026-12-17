package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.application.port.NotificationDeliveryPort;
import com.ltz.event.application.port.NotificationDeliveryPort.Envelope;
import com.ltz.event.application.service.AccountErasureService;
import com.ltz.event.application.service.EventManagementService;
import com.ltz.event.application.service.EventReminderService;
import com.ltz.event.domain.enums.EventPlatform;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.infrastructure.messaging.outbox.OutboxDispatcher;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Event → Notification bildirim akışı (NOT-EVT-01/02/03) gerçek servisler ve gerçek PostgreSQL ile: alıcı seçimi,
 * outbox'ın iş işlemiyle aynı transaction'da yazılması, hatırlatma tekilliği/yeniden planlama ve teslim anındaki
 * geçerlilik kontrolü. Yalnız notification-service'e giden HTTP ({@link NotificationDeliveryPort}) taklit edilir.
 * {@code max-recipients=2}: alıcı listesi parti başına bölünür.
 */
@SpringBootTest(properties = { "logging.level.root=WARN", "ltz.event.notifications.max-recipients=2",
		"ltz.event.notifications.relay.token-retry-seconds=0" })
class EventNotificationFlowTest extends EventIntegrationSupport {

	private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
	};

	private final JsonMapper json = JsonMapper.builder().build();
	private final UUID second = UUID.randomUUID();
	private final UUID third = UUID.randomUUID();

	@Autowired
	private EventManagementService management;
	@Autowired
	private EventReminderService reminders;
	@Autowired
	private OutboxDispatcher dispatcher;
	@Autowired
	private AccountErasureService erasure;
	@MockitoBean
	private NotificationDeliveryPort delivery;

	@BeforeEach
	void deliveryIsAvailable() {
		reset(delivery);
		when(delivery.isConfigured()).thenReturn(true);
	}

	// ---- NOT-EVT-02: iptal ----

	@Test
	void cancellationNotifiesOnlyCurrentParticipantsOnceAndExcludesTheActor() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		join(eventId, second);
		join(eventId, third);
		leave(eventId, third);

		as(organizer);
		management.cancelEvent(eventId);
		management.cancelEvent(eventId);

		List<Map<String, Object>> events = outbox("EventCancelled");
		assertThat(events).hasSize(1);
		assertThat(events.getFirst()).containsEntry("eventId", eventId.toString())
				.containsEntry("title", "Kişisel başlık")
				.containsEntry("actorId", organizer.toString());
		assertThat(recipients(events)).containsExactlyInAnyOrder(player.toString(), second.toString());
	}

	@Test
	void largeAudienceIsSplitIntoBoundedEvents() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		join(eventId, second);
		join(eventId, third);
		as(organizer);
		management.cancelEvent(eventId);
		List<Map<String, Object>> events = outbox("EventCancelled");
		assertThat(events).hasSize(2);
		assertThat(recipients(events)).hasSize(3).doesNotHaveDuplicates();
	}

	@Test
	void failedCancellationCreatesNoNotification() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		finish(eventId);
		as(organizer);
		assertThatThrownBy(() -> management.cancelEvent(eventId)).isInstanceOf(EventStateConflictException.class);
		assertThat(count()).isZero();
	}

	// ---- NOT-EVT-03: güncelleme ----

	@Test
	void savingWithoutChangesNotifiesNobody() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		EventResponse current = event(eventId);
		as(organizer);
		management.updateEvent(eventId, new UpdateEventRequest(current.title(), current.description(),
				current.startsAt(), current.endsAt(), null, List.of(), 5));
		assertThat(count()).isZero();
	}

	@Test
	void severalChangedFieldsProduceOneNotificationWithTheNewSchedule() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		Instant startsAt = inHours(6);
		as(organizer);
		management.updateEvent(eventId, new UpdateEventRequest("Yeni başlık", "Yeni açıklama", startsAt, inHours(8),
				null, List.of(EventPlatform.PC), 10));

		List<Map<String, Object>> events = outbox("EventUpdated");
		assertThat(events).hasSize(1);
		Map<String, Object> payload = events.getFirst();
		assertThat(payload).containsEntry("title", "Yeni başlık").containsEntry("startsAt", startsAt.toString());
		@SuppressWarnings("unchecked")
		List<String> fields = (List<String>) payload.get("changedFields");
		assertThat(fields).containsExactlyInAnyOrder("title", "description", "startsAt", "endsAt", "platforms",
				"capacity");
		assertThat(recipients(events)).containsExactly(player.toString());
	}

	@Test
	void rejectedUpdateCreatesNoNotification() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		join(eventId, second);
		as(organizer);
		UpdateEventRequest staleUpdate = new UpdateEventRequest("Yeni", "Yeni", inHours(5), inHours(6), null,
				List.of(), 1);
		assertThatThrownBy(() -> management.updateEvent(eventId, staleUpdate))
				.isInstanceOf(EventStateConflictException.class);
		assertThat(count()).isZero();
	}

	@Test
	void updateWithoutParticipantsNotifiesNobody() {
		UUID eventId = newEvent(null);
		as(organizer);
		management.updateEvent(eventId, new UpdateEventRequest("Yeni", "Yeni", inHours(5), inHours(6), null, List.of(),
				null));
		assertThat(count()).isZero();
	}

	// ---- NOT-EVT-01: hatırlatma ----

	@Test
	void reminderIsScheduledOncePerParticipantAndStartTime() {
		UUID soon = newEvent(null);
		UUID later = newEvent(null);
		moveStart(later, Duration.ofHours(5));
		join(soon, player);
		join(later, player);

		assertThat(reminders.scheduleDueReminders()).isEqualTo(1);
		assertThat(reminders.scheduleDueReminders()).isZero();

		join(soon, second);
		leave(soon, player);
		join(soon, player);
		assertThat(reminders.scheduleDueReminders()).isEqualTo(1);

		List<Map<String, Object>> events = outbox("EventReminderDue");
		assertThat(events).hasSize(2);
		assertThat(recipients(events)).containsExactlyInAnyOrder(player.toString(), second.toString());
		assertThat(events.getFirst()).containsEntry("eventId", soon.toString()).containsKey("startsAt");
	}

	@Test
	void noReminderForStartedCancelledOrLeftEvents() {
		UUID started = newEvent(null);
		join(started, player);
		start(started);
		UUID cancelled = newEvent(null);
		join(cancelled, player);
		as(organizer);
		management.cancelEvent(cancelled);
		UUID left = newEvent(null);
		join(left, second);
		leave(left, second);

		assertThat(reminders.scheduleDueReminders()).isZero();
		assertThat(outbox("EventReminderDue")).isEmpty();
	}

	@Test
	void rescheduledEventGetsANewReminderAndTheStaleOneIsDiscarded() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		reminders.scheduleDueReminders();
		as(organizer);
		Instant newStart = inHours(1);
		management.updateEvent(eventId, new UpdateEventRequest("Kişisel başlık", "Kişisel açıklama", newStart,
				inHours(3), null, List.of(), null));
		assertThat(reminders.scheduleDueReminders()).isEqualTo(1);

		dispatcher.dispatchBatch();

		ArgumentCaptor<Envelope> sent = ArgumentCaptor.forClass(Envelope.class);
		verify(delivery, times(2)).deliver(sent.capture());
		assertThat(sent.getAllValues()).extracting(Envelope::eventType)
				.containsExactlyInAnyOrder("EventUpdated", "EventReminderDue");
		Envelope reminder = sent.getAllValues().stream().filter(e -> "EventReminderDue".equals(e.eventType()))
				.findFirst().orElseThrow();
		assertThat(reminder.payload()).containsEntry("startsAt", newStart.toString());
		assertThat(reminder.producer()).isEqualTo("event-service");
		assertThat(statuses()).containsExactlyInAnyOrder("SENT", "SENT", "DISCARDED");
	}

	@Test
	void pendingRemindersAreDiscardedAfterCancellationOrWhenTheParticipantLeft() {
		UUID cancelledEvent = newEvent(null);
		join(cancelledEvent, player);
		UUID leftEvent = newEvent(null);
		join(leftEvent, second);
		reminders.scheduleDueReminders();
		as(organizer);
		management.cancelEvent(cancelledEvent);
		leave(leftEvent, second);

		dispatcher.dispatchBatch();

		ArgumentCaptor<Envelope> sent = ArgumentCaptor.forClass(Envelope.class);
		verify(delivery).deliver(sent.capture());
		assertThat(sent.getValue().eventType()).isEqualTo("EventCancelled");
		assertThat(statuses()).containsExactlyInAnyOrder("SENT", "DISCARDED", "DISCARDED");
	}

	@Test
	void reminderRecipientsAreNarrowedToCurrentParticipantsAtDelivery() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		join(eventId, second);
		reminders.scheduleDueReminders();
		leave(eventId, second);

		dispatcher.dispatchBatch();

		ArgumentCaptor<Envelope> sent = ArgumentCaptor.forClass(Envelope.class);
		verify(delivery).deliver(sent.capture());
		assertThat(sent.getValue().payload()).containsEntry("recipientIds", List.of(player.toString()));
	}

	// ---- Teslim: token yok, geçici hata, kalıcı red ----

	@Test
	void missingServiceTokenKeepsEventsPendingWithoutUsingAttempts() {
		cancelledEventWithParticipant();
		doThrow(new NotificationDeliveryPort.UnavailableException("no token")).when(delivery).deliver(any());

		assertThat(dispatcher.dispatchBatch()).isZero();
		assertThat(statuses()).containsExactly("PENDING");
		assertThat(jdbc.queryForObject("select attempts from outbox_events", Integer.class)).isZero();

		reset(delivery);
		assertThat(dispatcher.dispatchBatch()).isEqualTo(1);
		assertThat(statuses()).containsExactly("SENT");
	}

	@Test
	void transientFailureIsRetriedLaterAndRejectionFailsPermanently() {
		cancelledEventWithParticipant();
		doThrow(new IllegalStateException("connection refused")).when(delivery).deliver(any());
		dispatcher.dispatchBatch();
		assertThat(statuses()).containsExactly("PENDING");
		assertThat(jdbc.queryForObject("select attempts from outbox_events", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select next_attempt_at > now() from outbox_events", Boolean.class)).isTrue();

		jdbc.update("update outbox_events set next_attempt_at = now() - interval '1 second'");
		doThrow(new NotificationDeliveryPort.RejectedException("bad", null)).when(delivery).deliver(any());
		dispatcher.dispatchBatch();
		assertThat(statuses()).containsExactly("FAILED");
	}

	@Test
	void accountErasureRemovesTheUsersReminderRecords() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		join(eventId, second);
		reminders.scheduleDueReminders();
		erasure.erase(player);
		assertThat(jdbc.queryForList("select user_id from event_reminders", UUID.class)).containsExactly(second);
		verify(delivery, never()).deliver(any());
	}

	@Test
	void accountErasureRemovesTheUserFromNotificationPayloads() {
		UUID shared = newEvent(null);
		join(shared, player);
		join(shared, second);
		as(organizer);
		management.cancelEvent(shared);
		UUID alone = newEvent(null);
		join(alone, player);
		as(organizer);
		management.cancelEvent(alone);

		erasure.erase(player);

		assertThat(recipients(outbox("EventCancelled"))).containsExactly(second.toString());
		assertThat(statuses()).containsExactlyInAnyOrder("PENDING", "DISCARDED");
		assertThat(outbox("EventCancelled")).allSatisfy(payload -> assertThat(payload).containsKey("actorId"));

		erasure.erase(organizer);

		assertThat(outbox("EventCancelled")).allSatisfy(payload -> assertThat(payload).doesNotContainKey("actorId"));
		assertThat(recipients(outbox("EventCancelled"))).containsExactly(second.toString());
		dispatcher.dispatchBatch();
		verify(delivery, times(1)).deliver(any());
	}

	// ---- Yardımcılar ----

	private void cancelledEventWithParticipant() {
		UUID eventId = newEvent(null);
		join(eventId, player);
		as(organizer);
		management.cancelEvent(eventId);
	}

	private EventResponse event(UUID eventId) {
		as(organizer);
		return eventService.getEvent(eventId);
	}

	private void moveStart(UUID eventId, Duration offset) {
		Instant start = Instant.now().plus(offset).truncatedTo(ChronoUnit.MILLIS);
		jdbc.update("update events set starts_at = ?, ends_at = ? where id = ?", Timestamp.from(start),
				Timestamp.from(start.plus(Duration.ofHours(2))), eventId);
	}

	private List<Map<String, Object>> outbox(String type) {
		return jdbc.queryForList("select cast(payload as text) from outbox_events where event_type = ? order by occurred_at, id",
				String.class, type).stream().map(text -> json.readValue(text, MAP)).toList();
	}

	@SuppressWarnings("unchecked")
	private static List<String> recipients(List<Map<String, Object>> events) {
		return events.stream().flatMap(payload -> ((List<String>) payload.get("recipientIds")).stream()).toList();
	}

	private List<String> statuses() {
		return jdbc.queryForList("select status from outbox_events", String.class);
	}

	private int count() {
		return jdbc.queryForObject("select count(*) from outbox_events", Integer.class);
	}
}
