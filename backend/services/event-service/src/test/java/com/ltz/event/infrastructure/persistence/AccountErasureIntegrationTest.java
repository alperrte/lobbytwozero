package com.ltz.event.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ltz.event.api.dto.request.PollRequest;
import com.ltz.event.api.dto.response.PollResponse;
import com.ltz.event.application.service.AccountErasureService;
import com.ltz.event.application.service.PollService;
import com.ltz.event.domain.enums.EventType;

/** Hesap silme (KD-3) gerçek PostgreSQL'de: bitmiş etkinlikler, anonimleştirme ve eşzamanlı katılım. */
@SpringBootTest
class AccountErasureIntegrationTest extends EventIntegrationSupport {

	@Autowired
	private AccountErasureService erasureService;

	@Autowired
	private PollService pollService;

	@Autowired
	private DataSource dataSource;

	@Test
	void aFinishedEventIsNotCancelledAndOthersHistoryIsNotRewritten() {
		UUID finished = newEvent(5);
		join(finished, player);
		finish(finished);

		erasureService.erase(organizer);

		assertThat(statusOf(finished)).isEqualTo("PLANNED");
		assertThat(participationStatus(finished, player)).isEqualTo("ACTIVE");
		assertThat(participantCount(finished)).isEqualTo(1);
	}

	@Test
	void anUnfinishedEventIsCancelledTogetherWithItsRegistrations() {
		UUID upcoming = newEvent(5);
		UUID running = newEvent(5);
		join(upcoming, player);
		join(running, player);
		start(running);

		erasureService.erase(organizer);

		for (UUID eventId : List.of(upcoming, running)) {
			assertThat(statusOf(eventId)).isEqualTo("CANCELLED");
			assertThat(participationStatus(eventId, player)).isEqualTo("CANCELLED_BY_EVENT");
			assertConsistent(eventId);
		}
	}

	@Test
	void everyTextOfTheErasedOrganizerIsReplacedAndNothingElseOfTheirsRemains() {
		as(organizer);
		UUID polled = create(EventType.POLL, null, null).id();
		PollResponse poll = pollService.savePoll(polled, new PollRequest("Kişisel soru", List.of("Ali'nin", "Veli'nin")));
		start(polled);
		as(player);
		pollService.vote(polled, poll.options().get(0).id());
		finish(polled);

		UUID foreignOrganizer = UUID.randomUUID();
		as(foreignOrganizer);
		UUID foreign = create(EventType.POLL, null, null).id();
		PollResponse foreignPoll = pollService.savePoll(foreign, new PollRequest("Başkasının sorusu", List.of("X", "Y")));
		join(foreign, organizer);
		start(foreign);
		for (UUID voter : List.of(organizer, player)) {
			as(voter);
			pollService.vote(foreign, foreignPoll.options().get(0).id());
		}

		erasureService.erase(organizer);

		assertThat(text("select title from events where id = ?", polled)).isEqualTo("Silinmiş etkinlik");
		assertThat(text("select description from events where id = ?", polled))
				.isEqualTo("Bu etkinliğin düzenleyicisi hesabını sildi.");
		assertThat(count("select count(*) from events where id = ? and organizer_id is null", polled)).isEqualTo(1);
		assertThat(text("select question from event_polls where event_id = ?", polled)).isEqualTo("Silinmiş oylama");
		assertThat(jdbc.queryForList("""
				select o.label from event_poll_options o join event_polls p on p.id = o.poll_id
				where p.event_id = ? order by o.position
				""", String.class, polled)).containsExactly("Seçenek 1", "Seçenek 2");
		assertThat(count("select count(*) from event_poll_votes where user_id = ?", player))
				.as("other users' votes are kept").isEqualTo(2);

		assertThat(text("select title from events where id = ?", foreign)).isEqualTo("Kişisel başlık");
		assertThat(text("select question from event_polls where event_id = ?", foreign)).isEqualTo("Başkasının sorusu");
		assertThat(count("select count(*) from event_poll_votes where user_id = ?", organizer)).isZero();
		assertThat(count("select count(*) from event_participations where user_id = ?", organizer)).isZero();
		assertConsistent(foreign);
	}

	@Test
	void erasureIsIdempotentAndAnAccountWithoutDataIsFine() {
		UUID upcoming = newEvent(5);
		erasureService.erase(organizer);
		int version = count("select version from events where id = ?", upcoming);

		erasureService.erase(organizer);
		erasureService.erase(UUID.randomUUID());

		assertThat(count("select version from events where id = ?", upcoming)).isEqualTo(version);
	}

	/**
	 * Yarış: başka bir kullanıcının katılımı henüz commit edilmemişken organizatör silinir. Silme, etkinlik satırında
	 * beklemeli ve katılım commit edildikten sonra onu da iptal etmelidir; iptal edilmiş etkinlikte ACTIVE kayıt kalamaz.
	 */
	@Test
	void aJoinThatCommitsDuringErasureDoesNotLeaveAnActiveRegistrationBehind() throws Exception {
		UUID upcoming = newEvent(5);

		CompletableFuture<Void> erasure;
		try (Connection join = dataSource.getConnection()) {
			join.setAutoCommit(false);
			execute(join, """
					insert into event_participations (id, event_id, user_id, status, joined_at, created_at, updated_at)
					values (?, ?, ?, 'ACTIVE', now(), now(), now())
					""", UUID.randomUUID(), upcoming, player);
			execute(join, "update events set participant_count = participant_count + 1 where id = ?", upcoming);

			erasure = CompletableFuture.runAsync(() -> erasureService.erase(organizer));
			await("erasure waiting for the concurrent join")
					.atMost(Duration.ofSeconds(20))
					.pollInterval(Duration.ofMillis(20))
					.until(() -> count("""
							select count(*) from pg_stat_activity
							where datname = current_database() and wait_event_type = 'Lock'
							""") > 0);
			join.commit();
		}
		erasure.get(30, TimeUnit.SECONDS);

		assertThat(statusOf(upcoming)).isEqualTo("CANCELLED");
		assertThat(participationStatus(upcoming, player)).isEqualTo("CANCELLED_BY_EVENT");
		assertConsistent(upcoming);
	}

	private static void execute(Connection connection, String sql, Object... values) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			for (int i = 0; i < values.length; i++) {
				statement.setObject(i + 1, values[i]);
			}
			statement.executeUpdate();
		}
	}
}
