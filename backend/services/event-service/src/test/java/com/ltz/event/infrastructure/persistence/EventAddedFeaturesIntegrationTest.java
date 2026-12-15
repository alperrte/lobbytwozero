package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ltz.event.api.dto.request.CalendarRequest;
import com.ltz.event.api.dto.request.PageQuery;
import com.ltz.event.api.dto.request.PollRequest;
import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.api.dto.response.MyParticipationResponse;
import com.ltz.event.api.dto.response.ParticipantResponse;
import com.ltz.event.api.dto.response.PollResponse;
import com.ltz.event.application.service.EventManagementService;
import com.ltz.event.application.service.ParticipationQueryService;
import com.ltz.event.application.service.PollService;
import com.ltz.event.domain.enums.EventPlatform;
import com.ltz.event.domain.enums.EventStatus;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.enums.HistoryState;
import com.ltz.event.domain.enums.ParticipationStatus;
import com.ltz.event.domain.exception.EventActionForbiddenException;
import com.ltz.event.domain.exception.EventNotFoundException;
import com.ltz.event.domain.exception.EventRuleViolationException;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.domain.exception.GameNotAvailableException;
import com.ltz.event.domain.exception.PollNotFoundException;

/** Eklenen bağımsız uçlar: güncelleme, iptal, takvim, katılımcı listesi, kayıt geçmişi ve oylama. */
@SpringBootTest
class EventAddedFeaturesIntegrationTest extends EventIntegrationSupport {

	@Autowired
	private EventManagementService managementService;

	@Autowired
	private ParticipationQueryService participationQueries;

	@Autowired
	private PollService pollService;

	private static UpdateEventRequest change(String title, UUID gameId, Integer capacity) {
		return new UpdateEventRequest(title, "Yeni açıklama", inHours(5), inHours(7), gameId,
				List.of(EventPlatform.PC), capacity);
	}

	private static void assertStateConflict(Runnable action, EventStateConflictException.Reason reason) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(EventStateConflictException.class,
				exception -> assertThat(exception.getReason()).isEqualTo(reason));
	}

	@Test
	void theOrganizerUpdatesAnEventThatHasNotStarted() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		UUID gameId = UUID.randomUUID();
		when(gameCatalog.isAvailable(gameId)).thenReturn(true);

		as(organizer);
		EventResponse updated = managementService.updateEvent(eventId, change("Yeni başlık", gameId, 1));

		assertThat(updated.title()).isEqualTo("Yeni başlık");
		assertThat(updated.gameId()).isEqualTo(gameId);
		assertThat(updated.platforms()).containsExactly(EventPlatform.PC);
		assertThat(updated.capacity()).isEqualTo(1);
		assertThat(updated.participantCount()).isEqualTo(1);
		assertThat(updated.type()).isEqualTo(EventType.COMMUNITY);
		verify(gameCatalog).isAvailable(gameId);
	}

	@Test
	void updatesAreLimitedToTheOwnerTheScheduleAndTheCapacity() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		join(eventId, UUID.randomUUID());
		UpdateEventRequest valid = change("A", null, 5);
		UpdateEventRequest tooSmall = change("A", null, 1);
		UpdateEventRequest unknownGame = change("A", UUID.randomUUID(), 5);

		as(player);
		assertThatThrownBy(() -> managementService.updateEvent(eventId, valid))
				.isInstanceOf(EventActionForbiddenException.class);
		as(player, "ADMIN");
		assertThatThrownBy(() -> managementService.updateEvent(eventId, valid))
				.isInstanceOf(EventActionForbiddenException.class);
		as(organizer);
		assertStateConflict(() -> managementService.updateEvent(eventId, tooSmall),
				EventStateConflictException.Reason.CAPACITY_BELOW_PARTICIPANTS);
		assertThatThrownBy(() -> managementService.updateEvent(eventId, unknownGame))
				.isInstanceOf(GameNotAvailableException.class);
		start(eventId);
		assertStateConflict(() -> managementService.updateEvent(eventId, valid),
				EventStateConflictException.Reason.EVENT_ALREADY_STARTED);
		assertThat(text("select title from events where id = ?", eventId)).isEqualTo("Kişisel başlık");
	}

	@Test
	void cancellingIsOwnerOnlyIdempotentAndClosesRegistration() {
		UUID eventId = newEvent(5);
		join(eventId, player);

		as(player, "MODERATOR");
		assertThatThrownBy(() -> managementService.cancelEvent(eventId))
				.isInstanceOf(EventActionForbiddenException.class);
		as(organizer);
		EventResponse cancelled = managementService.cancelEvent(eventId);
		EventResponse again = managementService.cancelEvent(eventId);

		assertThat(cancelled.status()).isEqualTo(EventStatus.CANCELLED);
		assertThat(again.status()).isEqualTo(EventStatus.CANCELLED);
		assertThat(participationStatus(eventId, player)).isEqualTo("CANCELLED_BY_EVENT");
		assertConsistent(eventId);
		assertThat(outcomeOfJoin(eventId)).isEqualTo("EVENT_NOT_OPEN");
	}

	@Test
	void aFinishedEventCannotBeCancelled() {
		UUID eventId = newEvent(5);
		finish(eventId);

		as(organizer);

		assertStateConflict(() -> managementService.cancelEvent(eventId), EventStateConflictException.Reason.EVENT_ENDED);
		assertThat(statusOf(eventId)).isEqualTo("PLANNED");
	}

	@Test
	void theCalendarReturnsTheSameItemsAsTheListForARange() {
		UUID eventId = newEvent(5);
		UUID cancelled = newEvent(5);
		managementService.cancelEvent(cancelled);
		join(eventId, player);

		as(player);

		assertThat(eventService.calendar(new CalendarRequest(inHours(0), inHours(24), null, null, null)).items())
				.singleElement().satisfies(item -> {
					assertThat(item.id()).isEqualTo(eventId);
					assertThat(item.viewerParticipation()).isEqualTo(ParticipationStatus.ACTIVE);
				});
		assertThat(eventService.calendar(new CalendarRequest(inHours(24), inHours(48), null, null, null)).items())
				.isEmpty();
	}

	@Test
	void theCalendarRefusesToTruncate() {
		jdbc.update("""
				insert into events (id, organizer_id, type, title, description, starts_at, ends_at, status, created_at,
				  updated_at)
				select gen_random_uuid(), ?, 'COMMUNITY', 'T', 'D', now() + interval '1 hour', now() + interval '2 hour',
				  'PLANNED', now(), now() from generate_series(1, 201)
				""", organizer);
		as(player);
		CalendarRequest range = new CalendarRequest(inHours(0), inHours(24), null, null, null);

		assertThatThrownBy(() -> eventService.calendar(range)).isInstanceOf(EventRuleViolationException.class);
	}

	@Test
	void theParticipantListIsVisibleToTheOrganizerRegistrantsAndModerators() {
		UUID eventId = newEvent(5);
		join(eventId, player);
		UUID stranger = UUID.randomUUID();
		PageQuery page = new PageQuery(null, null);

		for (UUID viewer : List.of(organizer, player)) {
			as(viewer);
			assertThat(participationQueries.participants(eventId, page).items()).extracting(ParticipantResponse::userId)
					.containsExactly(player);
		}
		as(stranger, "MODERATOR");
		assertThat(participationQueries.participants(eventId, page).totalItems()).isEqualTo(1);
		as(stranger);
		assertThatThrownBy(() -> participationQueries.participants(eventId, page))
				.isInstanceOf(EventActionForbiddenException.class);
		UUID missing = UUID.randomUUID();
		assertThatThrownBy(() -> participationQueries.participants(missing, page))
				.isInstanceOf(EventNotFoundException.class);
	}

	@Test
	void historyListsOnlyTheViewersRecordsByEventTiming() {
		UUID upcoming = newEvent(5);
		UUID ended = newEvent(5);
		UUID cancelled = newEvent(5);
		UUID ongoing = newEvent(5);
		for (UUID eventId : List.of(upcoming, ended, cancelled, ongoing)) {
			join(eventId, player);
		}
		join(upcoming, UUID.randomUUID());
		leave(upcoming, player);
		join(upcoming, player);
		finish(ended);
		start(ongoing);
		as(organizer);
		managementService.cancelEvent(cancelled);

		as(player);

		assertThat(history(null)).hasSize(5).anySatisfy(item -> assertThat(item.event().id()).isEqualTo(ongoing));
		assertThat(totalItems(null)).isEqualTo(5);
		assertThat(history(HistoryState.UPCOMING)).hasSize(2).allSatisfy(
				item -> assertThat(item.event().id()).isEqualTo(upcoming));
		assertThat(totalItems(HistoryState.UPCOMING)).isEqualTo(2);
		assertThat(history(HistoryState.COMPLETED)).singleElement().satisfies(item -> {
			assertThat(item.event().id()).isEqualTo(ended);
			assertThat(item.status()).isEqualTo(ParticipationStatus.ACTIVE);
		});
		assertThat(totalItems(HistoryState.COMPLETED)).isEqualTo(1);
		assertThat(history(HistoryState.CANCELLED)).singleElement()
				.satisfies(item -> assertThat(item.status()).isEqualTo(ParticipationStatus.CANCELLED_BY_EVENT));
		assertThat(totalItems(HistoryState.CANCELLED)).isEqualTo(1);
	}

	@Test
	void aPollIsManagedByTheOrganizerAndShowsResultsOnlyAfterTheEvent() {
		as(organizer);
		UUID eventId = create(EventType.POLL, null, null).id();
		assertThatThrownBy(() -> pollService.getPoll(eventId)).isInstanceOf(PollNotFoundException.class);
		PollRequest duplicate = new PollRequest("Soru", List.of("Aynı  Seçenek", "aynı seçenek"));
		assertThatThrownBy(() -> pollService.savePoll(eventId, duplicate))
				.isInstanceOf(EventRuleViolationException.class);
		PollResponse draft = pollService.savePoll(eventId, new PollRequest("Soru", List.of("A", "B")));
		PollResponse saved = pollService.savePoll(eventId, new PollRequest("Yeni soru", List.of("C", "D")));
		UUID first = saved.options().get(0).id();
		UUID second = saved.options().get(1).id();

		as(player);
		assertStateConflict(() -> pollService.vote(eventId, first), EventStateConflictException.Reason.VOTING_NOT_OPEN);
		start(eventId);
		UUID replaced = draft.options().get(0).id();
		assertThatThrownBy(() -> pollService.vote(eventId, replaced)).isInstanceOf(EventRuleViolationException.class);
		pollService.vote(eventId, first);
		pollService.vote(eventId, first);
		PollResponse changed = pollService.vote(eventId, second);

		assertThat(changed.myVoteOptionId()).isEqualTo(second);
		assertThat(changed.results()).as("no results while voting is open").isNull();
		as(organizer);
		PollRequest late = new PollRequest("Geç", List.of("E", "F"));
		assertStateConflict(() -> pollService.savePoll(eventId, late), EventStateConflictException.Reason.POLL_LOCKED);

		finish(eventId);
		assertThat(pollService.getPoll(eventId).results()).satisfies(results -> {
			assertThat(results.totalVotes()).isEqualTo(1);
			assertThat(results.options()).extracting(PollResponse.OptionResult::votes).containsExactly(0L, 1L);
		});
	}

	@Test
	void onlyPollEventsHaveAPoll() {
		UUID eventId = newEvent(null);
		PollRequest request = new PollRequest("Soru", List.of("A", "B"));

		assertStateConflict(() -> pollService.savePoll(eventId, request),
				EventStateConflictException.Reason.NOT_A_POLL_EVENT);
	}

	private List<MyParticipationResponse> history(HistoryState state) {
		return participationQueries.myParticipations(state, new PageQuery(null, null)).items();
	}

	private long totalItems(HistoryState state) {
		return participationQueries.myParticipations(state, new PageQuery(null, null)).totalItems();
	}

	private String outcomeOfJoin(UUID eventId) {
		try {
			return outcome(UUID.randomUUID(), () -> eventService.joinEvent(eventId)).call();
		} catch (Exception exception) {
			throw new IllegalStateException(exception);
		}
	}
}
