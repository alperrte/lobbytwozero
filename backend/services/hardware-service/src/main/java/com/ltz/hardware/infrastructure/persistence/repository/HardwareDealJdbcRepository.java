package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.api.dto.response.DealImageContent;
import com.ltz.hardware.api.dto.response.DealImageInfo;
import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.enums.DealVoteDirection;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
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

    /** Serializes vote changes of one post, so the counters always equal the stored vote rows. */
    public void lockPost(UUID postId) {
        jdbc.queryForList("SELECT id FROM hardware_deal_posts WHERE id = ? FOR UPDATE", UUID.class, postId);
    }

    /** Creates the vote or turns the existing one around; the (post, user) pair stays unique. */
    public void saveVote(UUID postId, UUID userId, DealVoteDirection direction) {
        jdbc.update("INSERT INTO hardware_deal_votes(id,post_id,user_id,direction,created_at) VALUES (?,?,?,?,now()) "
                + "ON CONFLICT (post_id,user_id) DO UPDATE SET direction = EXCLUDED.direction",
                UUID.randomUUID(), postId, userId, direction.name());
    }

    public void removeVote(UUID postId, UUID userId) {
        jdbc.update("DELETE FROM hardware_deal_votes WHERE post_id = ? AND user_id = ?", postId, userId);
    }

    public void adjustVotes(UUID postId, int upDelta, int downDelta) {
        jdbc.update("UPDATE hardware_deal_posts SET upvote_count = upvote_count + ?, downvote_count = downvote_count + ? "
                + "WHERE id = ?", upDelta, downDelta, postId);
    }

    public void adjustComments(UUID postId, int delta) {
        jdbc.update("UPDATE hardware_deal_posts SET comment_count = comment_count + ? WHERE id = ?", delta, postId);
    }

    public VoteCounts voteCounts(UUID postId) {
        return jdbc.queryForObject("SELECT upvote_count, downvote_count FROM hardware_deal_posts WHERE id = ?",
                (rs, row) -> new VoteCounts(rs.getInt(1), rs.getInt(2)), postId);
    }

    public Map<UUID, DealVoteDirection> votesAmong(UUID userId, Collection<UUID> postIds) {
        if (postIds.isEmpty()) return Map.of();
        var found = new HashMap<UUID, DealVoteDirection>();
        named.query("SELECT post_id, direction FROM hardware_deal_votes WHERE user_id = :user AND post_id IN (:ids)",
                Map.of("user", userId, "ids", postIds), (RowCallbackHandler) rs ->
                        found.put(rs.getObject(1, UUID.class), DealVoteDirection.valueOf(rs.getString(2))));
        return found;
    }

    /** Görseli ekler veya değiştirir (gönderi başına tek görsel); sürüm her değişimde artar, önbellek anahtarı olur. */
    public void upsertImage(UUID postId, String mimeType, int width, int height, byte[] content) {
        jdbc.update("INSERT INTO hardware_deal_post_images(post_id,mime_type,width,height,size_bytes,content,version,created_at,updated_at) "
                + "VALUES (?,?,?,?,?,?,0,now(),now()) ON CONFLICT (post_id) DO UPDATE SET mime_type = EXCLUDED.mime_type, "
                + "width = EXCLUDED.width, height = EXCLUDED.height, size_bytes = EXCLUDED.size_bytes, "
                + "content = EXCLUDED.content, version = hardware_deal_post_images.version + 1, updated_at = now()",
                postId, mimeType, width, height, content.length, content);
    }

    /** @return true when an image existed and was removed. */
    public boolean deleteImage(UUID postId) {
        return jdbc.update("DELETE FROM hardware_deal_post_images WHERE post_id = ?", postId) == 1;
    }

    /** Günlük yükleme kotası için: yazarın son {@code since} sonrasında eklediği/değiştirdiği görsel sayısı. */
    public int imageWritesSince(UUID authorId, java.time.Instant since) {
        var value = jdbc.queryForObject("SELECT count(*) FROM hardware_deal_post_images i JOIN hardware_deal_posts p "
                + "ON p.id = i.post_id WHERE p.author_id = ? AND i.updated_at > ?", Integer.class, authorId,
                java.sql.Timestamp.from(since));
        return value == null ? 0 : value;
    }

    public Optional<DealImageContent> imageContent(UUID postId) {
        return jdbc.query("SELECT content, mime_type FROM hardware_deal_post_images WHERE post_id = ?",
                (rs, row) -> new DealImageContent(rs.getBytes(1), rs.getString(2)), postId).stream().findFirst();
    }

    public Map<UUID, DealImageInfo> imagesAmong(Collection<UUID> postIds) {
        if (postIds.isEmpty()) return Map.of();
        var found = new HashMap<UUID, DealImageInfo>();
        named.query("SELECT post_id, width, height, mime_type, version FROM hardware_deal_post_images WHERE post_id IN (:ids)",
                Map.of("ids", postIds), (RowCallbackHandler) rs ->
                        found.put(rs.getObject(1, UUID.class), new DealImageInfo(rs.getInt(2), rs.getInt(3), rs.getString(4), rs.getLong(5))));
        return found;
    }

    public void audit(UUID actorId, String action, UUID targetId, String reason) {
        jdbc.update("INSERT INTO hardware_deal_audit(id,actor_id,action,target_id,reason) VALUES (?,?,?,?,?)",
                UUID.randomUUID(), actorId, action, targetId, CatalogText.clean(reason, 500));
    }

    public record VoteCounts(int up, int down) { }
}
