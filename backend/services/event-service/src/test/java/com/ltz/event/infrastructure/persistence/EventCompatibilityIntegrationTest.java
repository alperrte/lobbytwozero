package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.enums.ParticipationStatus;
import com.ltz.event.domain.exception.ParticipationConflictException;

/**
 * Mevcut tüketicilerin dayandığı davranışlar gerçek veritabanında: geç katılım, ayrılıp yeniden katılma, oyunsuz oyun
 * gecesi ve sınırsız oluşturma sürer. Tek daraltma bitmiş etkinlikten ayrılmanın engellenmesidir (hata düzeltmesi).
 */
@SpringBootTest
class EventCompatibilityIntegrationTest extends EventIntegrationSupport {

	@Test
	void aRunningEventStillAcceptsRegistrationsAndLetsThemLeave() {
		UUID eventId = newEvent(5);
		start(eventId);

		as(player);
		EventResponse before = eventService.getEvent(eventId);
		join(eventId, player);
		leave(eventId, player);

		assertThat(before.joinable()).isTrue();
		assertThat(participationStatus(eventId, player)).isEqualTo("CANCELLED_BY_USER");
		assertConsistent(eventId);
	}

	@Test
	void leavingNeverBlocksJoiningTheSameOrAnotherEventAgain() {
		UUID first = newEvent(5);
		UUID second = newEvent(5);
		join(first, player);
		leave(first, player);

		join(second, player);
		join(first, player);

		assertThat(count("select count(*) from event_participations where user_id = ? and status = 'ACTIVE'", player))
				.isEqualTo(2);
		as(player);
		assertThat(eventService.getEvent(first).viewerParticipation()).isEqualTo(ParticipationStatus.ACTIVE);
	}

	@Test
	void aGameNightWithoutAGameAndManyEventsADayAreStillAccepted() {
		as(organizer);

		for (int i = 0; i < 12; i++) {
			assertThat(create(EventType.GAME_NIGHT, null, null).gameId()).isNull();
		}

		assertThat(count("select count(*) from events where organizer_id = ?", organizer)).isEqualTo(12);
	}

	@Test
	void leavingAFinishedEventIsRejectedAndTheRecordIsKept() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		finish(eventId);

		assertThatThrownBy(() -> leave(eventId, player))
				.isInstanceOfSatisfying(ParticipationConflictException.class, exception -> assertThat(exception.getReason())
						.isEqualTo(ParticipationConflictException.Reason.EVENT_NOT_OPEN));

		assertThat(participationStatus(eventId, player)).isEqualTo("ACTIVE");
		assertThat(participantCount(eventId)).isEqualTo(1);
	}

	@Test
	void storedAndReturnedStatusesAreNotAdvancedByTime() {
		UUID running = newEvent(5);
		UUID ended = newEvent(5);
		start(running);
		finish(ended);

		as(player);

		assertThat(eventService.getEvent(running).status()).hasToString("PLANNED");
		assertThat(eventService.getEvent(ended).status()).hasToString("PLANNED");
		assertThat(eventService.getEvent(ended).joinable()).isFalse();
		assertThat(statusOf(ended)).isEqualTo("PLANNED");
	}
}
