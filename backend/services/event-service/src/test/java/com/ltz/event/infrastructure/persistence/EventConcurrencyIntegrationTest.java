package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.application.service.AccountErasureService;
import com.ltz.event.application.service.EventManagementService;

/**
 * Mevcut katılma/ayrılma akışının hesap silme, iptal ve güncellemeyle aynı anda çalışması gerçek kilitlerle. Beklenen
 * sonuçların dışında hata (özellikle karşılıklı kilitlenme) olmamalı, sayaç ve kayıtlar tutarlı kalmalıdır.
 */
@SpringBootTest
class EventConcurrencyIntegrationTest extends EventIntegrationSupport {

	private static final int ROUNDS = 15;

	@Autowired
	private AccountErasureService erasureService;

	@Autowired
	private EventManagementService managementService;

	@Test
	void simultaneousRegistrationsNeverExceedCapacity() throws Exception {
		UUID eventId = newEvent(3);
		List<Callable<String>> attempts = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			attempts.add(outcome(UUID.randomUUID(), () -> eventService.joinEvent(eventId)));
		}

		List<String> results = simultaneously(attempts);

		assertThat(results).filteredOn("OK"::equals).hasSize(3);
		assertThat(results).filteredOn("EVENT_FULL"::equals).hasSize(9);
		assertConsistent(eventId);
	}

	@Test
	void erasureTogetherWithLeavingAndJoiningNeverDeadlocks() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			emptyTables();
			UUID eventId = newEvent(null);
			List<Callable<String>> tasks = leavingAndJoining(eventId);
			tasks.add(outcome(organizer, () -> erasureService.erase(organizer)));

			List<String> results = simultaneously(tasks);

			assertThat(results).as("round %d", round)
					.isSubsetOf("OK", "EVENT_NOT_OPEN", "ParticipationNotFoundException");
			assertThat(statusOf(eventId)).isEqualTo("CANCELLED");
			assertConsistent(eventId);
		}
	}

	@Test
	void cancellingTogetherWithLeavingAndJoiningNeverDeadlocks() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			emptyTables();
			UUID eventId = newEvent(null);
			List<Callable<String>> tasks = leavingAndJoining(eventId);
			tasks.add(outcome(organizer, () -> managementService.cancelEvent(eventId)));

			List<String> results = simultaneously(tasks);

			assertThat(results).as("round %d", round)
					.isSubsetOf("OK", "EVENT_NOT_OPEN", "ParticipationNotFoundException");
			assertThat(statusOf(eventId)).isEqualTo("CANCELLED");
			assertConsistent(eventId);
		}
	}

	@Test
	void shrinkingCapacityWhilePeopleJoinNeverBreaksTheLimit() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			emptyTables();
			UUID eventId = newEvent(10);
			join(eventId, UUID.randomUUID());
			UpdateEventRequest shrink = new UpdateEventRequest("Küçük", "Açıklama", inHours(3), inHours(5), null, null, 3);
			List<Callable<String>> tasks = new ArrayList<>();
			tasks.add(outcome(organizer, () -> managementService.updateEvent(eventId, shrink)));
			for (int i = 0; i < 5; i++) {
				tasks.add(outcome(UUID.randomUUID(), () -> eventService.joinEvent(eventId)));
			}

			List<String> results = simultaneously(tasks);

			assertThat(results).as("round %d", round).isSubsetOf("OK", "EVENT_FULL", "EventStateConflictException");
			assertThat(participantCount(eventId))
					.isLessThanOrEqualTo(count("select capacity from events where id = ?", eventId));
			assertConsistent(eventId);
		}
	}

	/** Dört kayıtlı kullanıcı ayrılırken dört yeni kullanıcı katılır. */
	private List<Callable<String>> leavingAndJoining(UUID eventId) {
		List<Callable<String>> tasks = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			UUID registered = UUID.randomUUID();
			join(eventId, registered);
			tasks.add(outcome(registered, () -> eventService.cancelParticipation(eventId)));
			tasks.add(outcome(UUID.randomUUID(), () -> eventService.joinEvent(eventId)));
		}
		return tasks;
	}
}
