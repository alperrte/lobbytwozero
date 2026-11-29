package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.entity.CatalogText;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Atomic single-statement writes for votes, counters and the append-only audit trail.
 * Counters never touch the JPA version column, so a vote cannot invalidate an author's edit form.
 */
@Repository
public class HardwareDealJdbcRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public HardwareDealJdbcRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    /** @return true when the vote was created, false when the user had already voted. */
    public boolean addVote(UUID postId, UUID userId) {
        return jdbc.update("INSERT INTO hardware_deal_votes(id,post_id,user_id,created_at) VALUES (?,?,?,now()) "
                + "ON CONFLICT (post_id,user_id) DO NOTHING", UUID.randomUUID(), postId, userId) == 1;
    }

    /** @return true when a vote existed and was removed. */
    public boolean removeVote(UUID postId, UUID userId) {
        return jdbc.update("DELETE FROM hardware_deal_votes WHERE post_id = ? AND user_id = ?", postId, userId) == 1;
    }

    public void adjustVotes(UUID postId, int delta) {
        jdbc.update("UPDATE hardware_deal_posts SET upvote_count = upvote_count + ? WHERE id = ?", delta, postId);
    }

    public void adjustComments(UUID postId, int delta) {
        jdbc.update("UPDATE hardware_deal_posts SET comment_count = comment_count + ? WHERE id = ?", delta, postId);
    }

    public int upvoteCount(UUID postId) {
        var value = jdbc.queryForObject("SELECT upvote_count FROM hardware_deal_posts WHERE id = ?", Integer.class, postId);
        return value == null ? 0 : value;
    }

    public Set<UUID> votedAmong(UUID userId, Collection<UUID> postIds) {
        if (postIds.isEmpty()) return Set.of();
        return new HashSet<>(named.query("SELECT post_id FROM hardware_deal_votes WHERE user_id = :user AND post_id IN (:ids)",
                Map.of("user", userId, "ids", postIds), (ResultSet rs, int row) -> read(rs)));
    }

    public void audit(UUID actorId, String action, UUID targetId, String reason) {
        jdbc.update("INSERT INTO hardware_deal_audit(id,actor_id,action,target_id,reason) VALUES (?,?,?,?,?)",
                UUID.randomUUID(), actorId, action, targetId, CatalogText.clean(reason, 500));
    }

    private static UUID read(ResultSet rs) throws SQLException {
        return rs.getObject(1, UUID.class);
    }
}
