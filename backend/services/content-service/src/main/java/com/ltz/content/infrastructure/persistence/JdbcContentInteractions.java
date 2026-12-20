package com.ltz.content.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.domain.enums.VoteDirection;

/**
 * {@link ContentInteractionPort} için sabit SQL'ler (kullanıcı girdisi yalnız bağlı parametredir). Oy satırı ve sayaç güncellemesi
 * çağıranın transaction'ında çalışır; çağıran içerik satırını önceden kilitler, böylece aynı kişinin eşzamanlı oyları sıraya
 * girer ve sayaçlar tutarlı kalır.
 */
@Repository
public class JdbcContentInteractions implements ContentInteractionPort {

	private static final String CONTENT = "content";
	private static final String USER = "user";
	private static final String IDS = "ids";

	private final JdbcClient jdbc;

	public JdbcContentInteractions(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<VoteDirection> voteOf(UUID contentId, UUID userId) {
		return jdbc.sql("select direction from content_votes where content_id = :content and user_id = :user")
				.param(CONTENT, contentId).param(USER, userId)
				.query(String.class).optional().map(VoteDirection::valueOf);
	}

	@Override
	public Optional<VoteDirection> putVote(UUID contentId, UUID userId, VoteDirection direction, Instant now) {
		Optional<VoteDirection> previous = voteOf(contentId, userId);
		if (previous.isPresent() && previous.get() == direction) {
			return previous;
		}
		jdbc.sql("""
				insert into content_votes (content_id, user_id, direction, created_at, updated_at)
				values (:content, :user, :direction, :now, :now)
				on conflict (content_id, user_id) do update set direction = excluded.direction, updated_at = excluded.updated_at
				""")
				.param(CONTENT, contentId).param(USER, userId).param("direction", direction.name()).param("now", utc(now))
				.update();
		adjust(contentId, delta(direction, 1, previous.orElse(null)));
		return previous;
	}

	@Override
	public Optional<VoteDirection> removeVote(UUID contentId, UUID userId) {
		Optional<VoteDirection> previous = voteOf(contentId, userId);
		if (previous.isEmpty()) {
			return previous;
		}
		jdbc.sql("delete from content_votes where content_id = :content and user_id = :user")
				.param(CONTENT, contentId).param(USER, userId).update();
		adjust(contentId, delta(null, 0, previous.get()));
		return previous;
	}

	@Override
	public boolean markUpvoteNotified(UUID contentId, UUID userId, Instant now) {
		return jdbc.sql("""
				insert into content_upvote_notices (content_id, user_id, notified_at) values (:content, :user, :now)
				on conflict (content_id, user_id) do nothing
				""")
				.param(CONTENT, contentId).param(USER, userId).param("now", utc(now)).update() == 1;
	}

	@Override
	public void adjustCommentCount(UUID contentId, int delta) {
		jdbc.sql("update contents set comment_count = greatest(comment_count + :delta, 0) where id = :content")
				.param("delta", delta).param(CONTENT, contentId).update();
	}

	@Override
	public Counts counts(UUID contentId) {
		return counts(List.of(contentId)).getOrDefault(contentId, Counts.NONE);
	}

	@Override
	public Map<UUID, Counts> counts(Collection<UUID> contentIds) {
		if (contentIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, Counts> counts = new HashMap<>();
		jdbc.sql("select id, upvote_count, downvote_count, comment_count from contents where id in (:ids)")
				.param(IDS, contentIds)
				.query((rs, row) -> counts.put(rs.getObject("id", UUID.class), new Counts(rs.getInt("upvote_count"),
						rs.getInt("downvote_count"), rs.getInt("comment_count"))))
				.list();
		return counts;
	}

	@Override
	public Map<UUID, VoteDirection> votesOf(UUID userId, Collection<UUID> contentIds) {
		if (contentIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, VoteDirection> votes = new HashMap<>();
		jdbc.sql("select content_id, direction from content_votes where user_id = :user and content_id in (:ids)")
				.param(USER, userId).param(IDS, contentIds)
				.query((rs, row) -> votes.put(rs.getObject("content_id", UUID.class),
						VoteDirection.valueOf(rs.getString("direction"))))
				.list();
		return votes;
	}

	@Override
	public void deleteForContent(UUID contentId) {
		jdbc.sql("delete from content_votes where content_id = :content").param(CONTENT, contentId).update();
		jdbc.sql("delete from content_upvote_notices where content_id = :content").param(CONTENT, contentId).update();
		jdbc.sql("update contents set upvote_count = 0, downvote_count = 0, comment_count = 0 where id = :content")
				.param(CONTENT, contentId).update();
	}

	@Override
	public void eraseAccount(UUID accountId, UUID erasedAccount, Instant now) {
		// Önce sayaçlar: kişinin oyları içerik başına düşülür, sonra oy satırları silinir.
		jdbc.sql("""
				update contents c set
				    upvote_count = greatest(c.upvote_count - v.ups, 0),
				    downvote_count = greatest(c.downvote_count - v.downs, 0)
				from (select content_id,
				             count(*) filter (where direction = 'UP') as ups,
				             count(*) filter (where direction = 'DOWN') as downs
				      from content_votes where user_id = :user group by content_id) v
				where c.id = v.content_id
				""").param(USER, accountId).update();
		jdbc.sql("delete from content_votes where user_id = :user").param(USER, accountId).update();
		jdbc.sql("delete from content_upvote_notices where user_id = :user").param(USER, accountId).update();
		// Görünür yorumlar sayaçtan düşer; satır anonim yer tutucu olarak kalır (başkalarının yanıtları korunur).
		jdbc.sql("""
				update contents c set comment_count = greatest(c.comment_count - x.visible, 0)
				from (select content_id, count(*) as visible from content_comments
				      where author_id = :user and status = 'VISIBLE' group by content_id) x
				where c.id = x.content_id
				""").param(USER, accountId).update();
		jdbc.sql("""
				update content_comments set author_id = :erased, body = null, status = 'DELETED', updated_at = :now,
				    version = version + 1
				where author_id = :user
				""").param("erased", erasedAccount).param("now", utc(now)).param(USER, accountId).update();
	}

	/** Sayaç değişimi: yeni oy +1, önceki oy -1. */
	private static int[] delta(VoteDirection added, int addedWeight, VoteDirection removed) {
		int up = 0;
		int down = 0;
		if (added == VoteDirection.UP) {
			up += addedWeight;
		} else if (added == VoteDirection.DOWN) {
			down += addedWeight;
		}
		if (removed == VoteDirection.UP) {
			up--;
		} else if (removed == VoteDirection.DOWN) {
			down--;
		}
		return new int[] { up, down };
	}

	private void adjust(UUID contentId, int[] delta) {
		jdbc.sql("""
				update contents set upvote_count = greatest(upvote_count + :up, 0),
				    downvote_count = greatest(downvote_count + :down, 0)
				where id = :content
				""").param("up", delta[0]).param("down", delta[1]).param(CONTENT, contentId).update();
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}
}
