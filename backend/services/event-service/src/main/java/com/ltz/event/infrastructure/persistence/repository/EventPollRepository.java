package com.ltz.event.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.event.domain.entity.EventPoll;

/**
 * Oylama deposu (EVT-20). Oylar yalnız sayım, izleyicinin kendi oyu, yazma ve silme için native sorgularla erişilir;
 * başka kullanıcının tercihini döndüren sorgu yoktur.
 */
public interface EventPollRepository extends JpaRepository<EventPoll, UUID> {

	/** Bir seçeneğin oy sayısı. */
	interface OptionVotes {
		UUID getOptionId();

		long getVotes();
	}

	Optional<EventPoll> findByEventId(UUID eventId);

	@Query(value = "select exists (select 1 from event_poll_votes where poll_id = :pollId)", nativeQuery = true)
	boolean hasVotes(@Param("pollId") UUID pollId);

	@Query(value = "select option_id from event_poll_votes where poll_id = :pollId and user_id = :userId",
			nativeQuery = true)
	Optional<UUID> voteOf(@Param("pollId") UUID pollId, @Param("userId") UUID userId);

	@Query(value = """
			select option_id as "optionId", count(*) as "votes" from event_poll_votes
			where poll_id = :pollId group by option_id
			""", nativeQuery = true)
	List<OptionVotes> countVotes(@Param("pollId") UUID pollId);

	/** Kullanıcı başına tek oy: ilk oy eklenir, sonraki aynı kaydı değiştirir (tekrar istek güvenlidir). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			insert into event_poll_votes (poll_id, user_id, option_id, created_at, updated_at)
			values (:pollId, :userId, :optionId, :now, :now)
			on conflict (poll_id, user_id) do update set option_id = excluded.option_id, updated_at = excluded.updated_at
			""", nativeQuery = true)
	int saveVote(@Param("pollId") UUID pollId, @Param("userId") UUID userId, @Param("optionId") UUID optionId,
			@Param("now") Instant now);

	/** Hesap silme (karar 9A): düzenleyicinin oylama soruları sabit metne döner. Başkalarının oyları korunur. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_polls set question = :question, updated_at = :now, version = version + 1
			where event_id in (select id from events where organizer_id = :accountId)
			""", nativeQuery = true)
	int anonymizeQuestionsOfOrganizer(@Param("accountId") UUID accountId, @Param("question") String question,
			@Param("now") Instant now);

	/** Hesap silme: seçenek metinleri sıra numaralı sabit metne döner. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_poll_options set label = :labelPrefix || ' ' || (position + 1)
			where poll_id in (select p.id from event_polls p join events e on e.id = p.event_id
			                  where e.organizer_id = :accountId)
			""", nativeQuery = true)
	int anonymizeOptionsOfOrganizer(@Param("accountId") UUID accountId, @Param("labelPrefix") String labelPrefix);

	/** Hesap silme: kullanıcının kendi oyları silinir. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "delete from event_poll_votes where user_id = :accountId", nativeQuery = true)
	int deleteVotesByUser(@Param("accountId") UUID accountId);
}
