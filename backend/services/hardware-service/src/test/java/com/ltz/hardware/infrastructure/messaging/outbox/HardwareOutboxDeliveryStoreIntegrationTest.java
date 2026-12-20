package com.ltz.hardware.infrastructure.messaging.outbox;

import com.ltz.hardware.domain.entity.HardwareReviewText;
import com.ltz.hardware.domain.enums.HardwareModerationEventType;
import com.ltz.hardware.domain.enums.HardwareModerationTargetType;
import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Açılış aktarımı ve outbox teslim sorgularını gerçek PostgreSQL şemasında doğrular. Servis sırrı tanımlı
 * olmadığından zamanlanmış relay bu testte satırlara dokunmaz.
 */
@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
class HardwareOutboxDeliveryStoreIntegrationTest extends PostgresIntegrationSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired HardwareOutboxDeliveryStore store;
    @Autowired HardwareModerationBackfill backfill;

    private final List<UUID> createdPosts = new ArrayList<>();

    /** Başka testlerin bıraktığı kampanya raporları bu testin aktarımına karışmasın. */
    @BeforeEach
    void isolateFromEarlierDealReports() {
        jdbc.update("UPDATE hardware_deal_reports SET queued_at=now() WHERE queued_at IS NULL");
    }

    @AfterEach
    void removeDealFixtures() {
        for (UUID post : createdPosts) {
            jdbc.update("DELETE FROM hardware_deal_reports WHERE post_id=?", post);
            jdbc.update("DELETE FROM hardware_deal_posts WHERE id=?", post);
        }
    }

    private UUID review(UUID author) {
        UUID product = UUID.randomUUID();
        jdbc.update("INSERT INTO hardware_products(id,category,model,normalized_model) VALUES (?,'CPU',?,?)",
                product, product.toString(), product.toString());
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO hardware_reviews(id,product_id,user_id,body,body_hash,created_at,updated_at)
                VALUES (?,?,?,'Moderation review',?,now(),now())
                """, id, product, author, HardwareReviewText.hash("Moderation review"));
        return id;
    }

    private UUID reviewReport(UUID review) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO hardware_review_reports(id,review_id,reporter_id,reason,created_at) VALUES (?,?,?,'SPAM',now())",
                id, review, UUID.randomUUID());
        return id;
    }

    private UUID post(UUID author) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO hardware_deal_posts(id,author_id,category,title,body,created_at,updated_at)
                VALUES (?,?,'OTHER','Moderation deal','Moderation deal body text',now(),now())
                """, id, author);
        createdPosts.add(id);
        return id;
    }

    private UUID dealReport(UUID post) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO hardware_deal_reports(id,post_id,reporter_id,reason,created_at) VALUES (?,?,?,'SPAM',now())",
                id, post, UUID.randomUUID());
        return id;
    }

    private String status(UUID event) {
        return jdbc.queryForObject("SELECT status FROM outbox_events WHERE id=?", String.class, event);
    }

    /** Bekleyen inceleme ve kampanya raporları bir kez olaya dönüşür; tekrar çalışma yeni olay üretmez. */
    @Test
    void backfillQueuesEachPendingReportOnce() {
        UUID reviewAuthor = UUID.randomUUID(), dealAuthor = UUID.randomUUID();
        UUID review = review(reviewAuthor), post = post(dealAuthor);
        UUID reviewReport = reviewReport(review), dealReport = dealReport(post);

        backfill.queuePendingReports();
        backfill.queuePendingReports();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE event_type='ContentReported' "
                + "AND aggregate_id IN (?,?)", Integer.class, review, post)).isEqualTo(2);
        UUID linked = jdbc.queryForObject("SELECT outbox_event_id FROM hardware_review_reports WHERE id=?", UUID.class,
                reviewReport);
        assertThat(linked).isNotNull();
        assertThat(jdbc.queryForObject("SELECT queued_at IS NOT NULL FROM hardware_deal_reports WHERE id=?", Boolean.class,
                dealReport)).isTrue();
        assertThat(store.unqueuedReviewReports(10)).isEmpty();
        assertThat(store.unqueuedDealReports(10)).isEmpty();

        var reported = store.linkedReviewReport(linked).orElseThrow();
        assertThat(reported.reportId()).isEqualTo(reviewReport);
        assertThat(reported.targetType()).isEqualTo(HardwareModerationTargetType.HARDWARE_REVIEW);
        assertThat(reported.targetId()).isEqualTo(review);
        assertThat(reported.targetAuthorId()).isEqualTo(reviewAuthor);
        assertThat(reported.reason()).isEqualTo("SPAM");
        assertThat(store.linkedReviewReport(UUID.randomUUID())).isEmpty();
    }

    /** Sahiplenme, kira süresi, sonuç işaretleri ve erteleme satırları beklenen durumlara taşır. */
    @Test
    void claimedEventsFollowTheDeliveryLifecycle() {
        reviewReport(review(UUID.randomUUID()));
        dealReport(post(UUID.randomUUID()));
        backfill.queuePendingReports();
        assertThat(store.hasDue()).isTrue();

        var claimed = store.claimDue(10, Duration.ofMinutes(1));
        assertThat(claimed).hasSize(2)
                .allSatisfy(delivery -> assertThat(delivery.type()).isEqualTo(HardwareModerationEventType.CONTENT_REPORTED))
                .isSortedAccordingTo(java.util.Comparator.comparing(HardwareOutboxDelivery::occurredAt));
        assertThat(claimed.getFirst().attempts()).isZero();
        assertThat(claimed.getFirst().envelope()).contains("ContentReported");
        // Kira süresince aynı satırlar yeniden seçilmez.
        assertThat(store.hasDue()).isFalse();
        assertThat(store.claimDue(10, Duration.ofMinutes(1))).isEmpty();

        UUID sent = claimed.get(0).id(), retried = claimed.get(1).id();
        store.markSent(sent);
        store.retry(retried, Instant.now().minusSeconds(1));
        assertThat(status(sent)).isEqualTo("SENT");
        assertThat(store.claimDue(10, Duration.ofMinutes(1))).extracting(HardwareOutboxDelivery::id).containsExactly(retried);

        store.defer(retried, Instant.now().minusSeconds(1));
        var again = store.claimDue(10, Duration.ofMinutes(1));
        assertThat(again).extracting(HardwareOutboxDelivery::attempts).containsExactly(1);

        store.markUnrouted(retried);
        assertThat(status(retried)).isEqualTo("UNROUTED");
        jdbc.update("UPDATE outbox_events SET status='PENDING',next_attempt_at=NULL WHERE id=?", retried);
        store.markFailed(retried);
        assertThat(status(retried)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_events WHERE id=?", Integer.class, retried)).isEqualTo(2);
        assertThat(store.hasDue()).isFalse();
    }
}
