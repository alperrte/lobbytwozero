package com.ltz.admin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Action;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "ltz.admin.moderation.max-attempts=3")
@Transactional
class ModerationPersistenceTest {
    @Autowired private CommunityModeration moderation;
    @Autowired private ModerationDeliveryStore deliveries;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void reportsDeduplicateAndHideRestorePreserveAccountAndTarget() {
        UUID event = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        assertThat(moderation.report(event, report, post, author, Instant.now())).isTrue();
        assertThat(moderation.report(event, report, post, author, Instant.now())).isFalse();
        var target = moderation.cases(0).getFirst();
        UUID caseId = target.id();
        assertThat(target.reportCount()).isEqualTo(1);

        var hide = moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Reviewed the report");
        assertThatThrownBy(() -> moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Duplicate"))
                .isInstanceOf(ResponseStatusException.class);
        var hideDelivery = deliveries.claim().orElseThrow();
        assertThat(hideDelivery.id()).isEqualTo(hide.id());
        assertThat(hideDelivery.postId()).isEqualTo(post);
        deliveries.applied(hideDelivery);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");

        moderation.decide(target.id(), moderator, "MODERATOR", Action.RESTORE, "Reopened after review");
        deliveries.applied(deliveries.claim().orElseThrow());
        assertThat(moderation.cases(0)).containsExactly(target);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id=?", Long.class, moderator))
                .isEqualTo(2);
    }

    @Test
    void casesAreOrderedByTheirLastReportNotTheirCreation() {
        Instant now = Instant.now();
        UUID oldPost = UUID.randomUUID();
        UUID newPost = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), oldPost, UUID.randomUUID(), now.minus(Duration.ofDays(3)));
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), newPost, UUID.randomUUID(), now.minus(Duration.ofDays(1)));
        assertThat(moderation.cases(0).getFirst().postId()).isEqualTo(newPost);

        moderation.report(UUID.randomUUID(), UUID.randomUUID(), oldPost, UUID.randomUUID(), now);

        var first = moderation.cases(0).getFirst();
        assertThat(first.postId()).isEqualTo(oldPost);
        assertThat(first.reportCount()).isEqualTo(2);
    }

    @Test
    void anAuthorCannotHideOrRestoreTheirOwnPost() {
        UUID author = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), author, Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();

        assertThatThrownBy(() -> moderation.decide(caseId, author, "MODERATOR", Action.HIDE, "Own post"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        assertThat(jdbc.queryForObject("select count(*) from moderation_actions where case_id=?", Long.class, caseId))
                .isZero();
    }

    @Test
    void aDecisionThatCannotBeDeliveredFailsAfterTheAttemptLimitAndFreesTheCase() {
        UUID moderator = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();
        var decision = moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Reviewed the report");

        for (int attempt = 1; attempt <= 3; attempt++) {
            jdbc.update("update moderation_actions set next_attempt_at=now() where id=?", decision.id());
            var pending = deliveries.claim().orElseThrow();
            assertThat(pending.version()).isEqualTo(attempt);
            deliveries.defer(pending);
        }

        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class, decision.id()))
                .isEqualTo("FAILED");
        assertThat(deliveries.hasDue()).isFalse();
        var shown = moderation.cases(0).getFirst();
        assertThat(shown.pendingAction()).isNull();
        assertThat(shown.failedAction()).isEqualTo("HIDE");

        var retry = moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Trying again");
        assertThat(retry.applyStatus()).isEqualTo("PENDING_APPLY");
        assertThat(moderation.cases(0).getFirst().failedAction()).isNull();
    }
}
