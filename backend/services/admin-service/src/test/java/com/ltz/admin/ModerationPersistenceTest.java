package com.ltz.admin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Action;
import com.ltz.admin.application.service.CommunityModeration.TargetType;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.ltz.admin.application.service.CommunityModeration.TargetType.COMMENT;
import static com.ltz.admin.application.service.CommunityModeration.TargetType.POST;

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
        assertThat(moderation.report(event, report, POST, post, author, Instant.now())).isTrue();
        assertThat(moderation.report(event, report, POST, post, author, Instant.now())).isFalse();
        var target = moderation.cases(0).getFirst();
        UUID caseId = target.id();
        assertThat(target.reportCount()).isEqualTo(1);

        var hide = moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Reviewed the report");
        assertThatThrownBy(() -> moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Duplicate"))
                .isInstanceOf(ResponseStatusException.class);
        var hideDelivery = deliveries.claim().orElseThrow();
        assertThat(hideDelivery.id()).isEqualTo(hide.id());
        assertThat(hideDelivery.targetId()).isEqualTo(post);
        assertThat(hideDelivery.targetType()).isEqualTo("POST");
        deliveries.applied(hideDelivery);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");

        moderation.decide(target.id(), moderator, "MODERATOR", Action.RESTORE, "Reopened after review");
        deliveries.applied(deliveries.claim().orElseThrow());
        assertThat(moderation.cases(0)).containsExactly(target);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id=?", Long.class, moderator))
                .isEqualTo(2);
    }

    @Test
    void aCommentReportBecomesACommentCaseAndItsDecisionTargetsTheComment() {
        UUID comment = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        assertThat(moderation.report(UUID.randomUUID(), UUID.randomUUID(), COMMENT, comment, UUID.randomUUID(),
                Instant.now())).isTrue();
        var target = moderation.cases(0).getFirst();
        assertThat(target.targetType()).isEqualTo(TargetType.COMMENT);
        assertThat(target.targetId()).isEqualTo(comment);
        assertThat(target.postId()).isNull();

        moderation.decide(target.id(), moderator, "MODERATOR", Action.HIDE, "Abusive reply");
        var delivery = deliveries.claim().orElseThrow();
        assertThat(delivery.targetType()).isEqualTo("COMMENT");
        assertThat(delivery.targetId()).isEqualTo(comment);
        deliveries.applied(delivery);

        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");
        assertThat(jdbc.queryForObject("select target_type from audit_logs where actor_id=?", String.class, moderator))
                .isEqualTo("COMMENT");
    }

    @Test
    void aPostAndACommentWithTheSameIdAreSeparateCases() {
        UUID id = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, id, UUID.randomUUID(), Instant.now());
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), COMMENT, id, UUID.randomUUID(), Instant.now());

        assertThat(moderation.cases(0)).extracting(CommunityModeration.Case::targetType)
                .containsExactlyInAnyOrder(TargetType.POST, TargetType.COMMENT);
    }

    @Test
    void dismissClosesTheCaseWithoutHidingAndANewReportReopensIt() {
        UUID post = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, post, UUID.randomUUID(), Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();

        moderation.decide(caseId, moderator, "MODERATOR", Action.DISMISS, "No rule was broken");
        var delivery = deliveries.claim().orElseThrow();
        assertThat(delivery.action()).isEqualTo("DISMISS");
        deliveries.applied(delivery);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("DISMISSED");

        for (Action action : Action.values()) {
            assertThatThrownBy(() -> moderation.decide(caseId, moderator, "MODERATOR", action, "Already dismissed"))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("409");
        }

        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, post, UUID.randomUUID(), Instant.now());
        var reopened = moderation.cases(0).getFirst();
        assertThat(reopened.status()).isEqualTo("OPEN");
        assertThat(reopened.reportCount()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id=? and action='DISMISS'",
                Long.class, moderator)).isEqualTo(1);
    }

    @Test
    void restoreAndDismissAreRejectedInTheWrongState() {
        UUID moderator = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, UUID.randomUUID(), UUID.randomUUID(),
                Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();
        assertThatThrownBy(() -> moderation.decide(caseId, moderator, "MODERATOR", Action.RESTORE, "Not hidden"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");

        moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Reviewed the report");
        deliveries.applied(deliveries.claim().orElseThrow());
        assertThatThrownBy(() -> moderation.decide(caseId, moderator, "MODERATOR", Action.DISMISS, "Already hidden"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    }

    @Test
    void casesAreOrderedByTheirLastReportNotTheirCreation() {
        Instant now = Instant.now();
        UUID oldPost = UUID.randomUUID();
        UUID newPost = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, oldPost, UUID.randomUUID(),
                now.minus(Duration.ofDays(3)));
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, newPost, UUID.randomUUID(),
                now.minus(Duration.ofDays(1)));
        assertThat(moderation.cases(0).getFirst().postId()).isEqualTo(newPost);

        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, oldPost, UUID.randomUUID(),
                now);

        var first = moderation.cases(0).getFirst();
        assertThat(first.postId()).isEqualTo(oldPost);
        assertThat(first.reportCount()).isEqualTo(2);
    }

    @Test
    void anAuthorCannotHideOrRestoreTheirOwnPost() {
        UUID author = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, UUID.randomUUID(), author, Instant.now());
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
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), POST, UUID.randomUUID(), UUID.randomUUID(),
                Instant.now());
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

    @Test
    void aContentCommentCaseKeepsItsNewsAndARejectedDecisionFailsAtOnceAndFreesTheCase() {
        UUID admin = UUID.randomUUID();
        UUID comment = UUID.randomUUID();
        UUID news = UUID.randomUUID();
        moderation.report(UUID.randomUUID(), UUID.randomUUID(), CommunityModeration.CONTENT_SOURCE, TargetType.NEWS_COMMENT,
                comment, UUID.randomUUID(), news, Instant.now());
        var shown = moderation.cases(0).getFirst();
        assertThat(shown.sourceService()).isEqualTo(CommunityModeration.CONTENT_SOURCE);
        assertThat(shown.targetType()).isEqualTo(TargetType.NEWS_COMMENT);
        assertThat(shown.contextId()).isEqualTo(news);

        var decision = moderation.decide(shown.id(), admin, "ADMIN", Action.HIDE, "Harassment confirmed");
        var pending = deliveries.claim().orElseThrow();
        // Content teslimi karar vereni, rolünü ve gerekçeyi taşır.
        assertThat(pending.sourceService()).isEqualTo(CommunityModeration.CONTENT_SOURCE);
        assertThat(pending.actorId()).isEqualTo(admin);
        assertThat(pending.actorRole()).isEqualTo("ADMIN");
        assertThat(pending.reason()).isEqualTo("Harassment confirmed");

        // Eski sürümle gelen ret etkisizdir; güncel sürümle karar kalıcı olarak FAILED olur ve yeniden denenmez.
        deliveries.reject(new ModerationDeliveryStore.Pending(pending.id(), pending.caseId(), pending.targetType(),
                pending.targetId(), pending.action(), pending.createdAt(), pending.version() + 1));
        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class, decision.id()))
                .isEqualTo("PENDING_APPLY");
        deliveries.reject(pending);
        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class, decision.id()))
                .isEqualTo("FAILED");
        assertThat(deliveries.hasDue()).isFalse();
        assertThat(moderation.cases(0).getFirst().failedAction()).isEqualTo("HIDE");
        assertThat(moderation.decide(shown.id(), admin, "ADMIN", Action.DISMISS, "Second review").applyStatus())
                .isEqualTo("PENDING_APPLY");
    }
}
