package com.ltz.admin;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.HardwareModerationSync;
import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.DeliveryFailure;
import com.ltz.admin.domain.enums.EventOutcome;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.ltz.admin.domain.enums.TargetType.COMMENT;
import static com.ltz.admin.domain.enums.TargetType.HARDWARE_REVIEW;
import static com.ltz.admin.domain.enums.TargetType.POST;

@SpringBootTest(properties = "ltz.admin.moderation.max-attempts=3")
@Transactional
class ModerationPersistenceTest {
    @Autowired private CommunityModeration moderation;
    @Autowired private ModerationDeliveryStore deliveries;
    @Autowired private HardwareModerationSync hardwareSync;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void reportsDeduplicateAndHideRestorePreserveAccountAndTarget() {
        UUID event = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        assertThat(report(event, report, POST, post, author, Instant.now())).isTrue();
        assertThat(report(event, report, POST, post, author, Instant.now())).isFalse();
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
        assertThat(report(COMMENT, comment, UUID.randomUUID(), Instant.now())).isTrue();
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
        report(POST, id, UUID.randomUUID(), Instant.now());
        report(COMMENT, id, UUID.randomUUID(), Instant.now());

        assertThat(moderation.cases(0)).extracting(CommunityModeration.Case::targetType)
                .containsExactlyInAnyOrder(TargetType.POST, TargetType.COMMENT);
    }

    @Test
    void dismissClosesTheCaseWithoutHidingAndANewReportReopensIt() {
        UUID post = UUID.randomUUID();
        UUID moderator = UUID.randomUUID();
        report(POST, post, UUID.randomUUID(), Instant.now());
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

        // Veritabanı ve test saati farkından etkilenmemesi için rapor zamanı ret kararından ileri alınır.
        report(POST, post, UUID.randomUUID(), Instant.now().plusSeconds(60));
        var reopened = moderation.cases(0).getFirst();
        assertThat(reopened.status()).isEqualTo("OPEN");
        assertThat(reopened.reportCount()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where actor_id=? and action='DISMISS'",
                Long.class, moderator)).isEqualTo(1);
    }

    @Test
    void restoreAndDismissAreRejectedInTheWrongState() {
        UUID moderator = UUID.randomUUID();
        report(POST, UUID.randomUUID(), UUID.randomUUID(), Instant.now());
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
        report(POST, oldPost, UUID.randomUUID(), now.minus(Duration.ofDays(3)));
        report(POST, newPost, UUID.randomUUID(), now.minus(Duration.ofDays(1)));
        assertThat(moderation.cases(0).getFirst().postId()).isEqualTo(newPost);

        report(POST, oldPost, UUID.randomUUID(), now);

        var first = moderation.cases(0).getFirst();
        assertThat(first.postId()).isEqualTo(oldPost);
        assertThat(first.reportCount()).isEqualTo(2);
    }

    @Test
    void anAuthorCannotHideOrRestoreTheirOwnPost() {
        UUID author = UUID.randomUUID();
        report(POST, UUID.randomUUID(), author, Instant.now());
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
        report(POST, UUID.randomUUID(), UUID.randomUUID(), Instant.now());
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
        assertThat(shown.failureReason()).isEqualTo("ATTEMPTS_EXHAUSTED");

        var retry = moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Trying again");
        assertThat(retry.applyStatus()).isEqualTo("PENDING_APPLY");
        assertThat(moderation.cases(0).getFirst().failedAction()).isNull();
    }

    @Test
    void aCommunityCaseReopensOnAnyNewReportEvenIfItIsOlderThanTheDismissal() {
        UUID post = UUID.randomUUID();
        report(POST, post, UUID.randomUUID(), Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();
        moderation.decide(caseId, UUID.randomUUID(), "MODERATOR", Action.DISMISS, "No rule was broken");
        deliveries.applied(deliveries.claim().orElseThrow());

        // Community davranışı değişmez: rapor zamanından bağımsız olarak reddedilmiş vaka yeniden açılır.
        report(POST, post, UUID.randomUUID(), Instant.now().minus(Duration.ofHours(1)));

        var reopened = moderation.cases(0).getFirst();
        assertThat(reopened.status()).isEqualTo("OPEN");
        assertThat(reopened.reportCount()).isEqualTo(2);
    }

    @Test
    void aLateHardwareReportOlderThanTheDismissalIsCountedButDoesNotReopenTheCase() {
        UUID review = UUID.randomUUID();
        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();
        moderation.decide(caseId, UUID.randomUUID(), "MODERATOR", Action.DISMISS, "No rule was broken");
        deliveries.applied(deliveries.claim().orElseThrow());

        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, Instant.now().minus(Duration.ofHours(1)));
        var dismissed = moderation.cases(0).getFirst();
        assertThat(dismissed.status()).isEqualTo("DISMISSED");
        assertThat(dismissed.reportCount()).isEqualTo(2);

        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, Instant.now().plusSeconds(60));
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("OPEN");
    }

    @Test
    void appliedHardwareDecisionsMoveTheHardwareCaseWithoutQueuingADelivery() {
        UUID review = UUID.randomUUID();
        Instant now = Instant.now();
        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, now);
        var opened = moderation.cases(0).getFirst();
        assertThat(opened.sourceService()).isEqualTo("hardware-service");
        var hide = applied(review, Action.HIDE, now.plusSeconds(1));

        assertThat(hardwareSync.apply(hide)).isEqualTo(EventOutcome.PROCESSED);
        assertThat(hardwareSync.apply(hide)).isEqualTo(EventOutcome.DUPLICATE);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");

        hardwareSync.apply(applied(review, Action.RESTORE, now.plusSeconds(2)));
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("OPEN");
        assertThat(deliveries.hasDue()).isFalse();
    }

    @Test
    void aDecisionThatArrivesBeforeTheCaseIsKeptAndAppliedWhenTheReportOpensTheCase() {
        UUID review = UUID.randomUUID();
        Instant now = Instant.now();
        assertThat(hardwareSync.apply(applied(review, Action.HIDE, now))).isEqualTo(EventOutcome.PROCESSED);
        assertThat(moderation.cases(0)).noneMatch(shown -> shown.targetId().equals(review));

        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, now.minusSeconds(5));

        var resolved = moderation.cases(0).getFirst();
        assertThat(resolved.targetId()).isEqualTo(review);
        assertThat(resolved.status()).isEqualTo("RESOLVED");
        assertThat(deliveries.hasDue()).isFalse();
    }

    @Test
    void outOfOrderDecisionsEndInTheStateOfTheNewestDecision() {
        UUID review = UUID.randomUUID();
        Instant now = Instant.now();
        // Gizleme ve geri açma ters sırada ulaşır; vaka yokken de varken son karar (RESTORE) geçerli olur.
        hardwareSync.apply(applied(review, Action.RESTORE, now.plusSeconds(2)));
        hardwareSync.apply(applied(review, Action.HIDE, now.plusSeconds(1)));
        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, now);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("OPEN");

        hardwareSync.apply(applied(review, Action.HIDE, now.plusSeconds(4)));
        assertThat(hardwareSync.apply(applied(review, Action.RESTORE, now.plusSeconds(3))))
                .isEqualTo(EventOutcome.PROCESSED);
        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");
    }

    @Test
    void anAppliedAdminDecisionIsNotUndoneByAnOlderDecisionThatArrivesLate() {
        UUID review = UUID.randomUUID();
        Instant before = Instant.now().minusSeconds(30);
        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, before);
        UUID caseId = moderation.cases(0).getFirst().id();
        moderation.decide(caseId, UUID.randomUUID(), "MODERATOR", Action.HIDE, "Reviewed the report");
        deliveries.applied(deliveries.claim().orElseThrow());

        hardwareSync.apply(applied(review, Action.RESTORE, before));

        assertThat(moderation.cases(0).getFirst().status()).isEqualTo("RESOLVED");
    }

    @Test
    void aPermanentRejectionFailsTheDecisionAtOnceWithItsReasonAndKeepsTheCase() {
        UUID review = UUID.randomUUID();
        report(ModerationSource.HARDWARE, HARDWARE_REVIEW, review, Instant.now());
        UUID caseId = moderation.cases(0).getFirst().id();
        UUID moderator = UUID.randomUUID();
        moderation.decide(caseId, moderator, "MODERATOR", Action.HIDE, "Reviewed the report");
        deliveries.applied(deliveries.claim().orElseThrow());
        var restore = moderation.decide(caseId, moderator, "MODERATOR", Action.RESTORE, "Appeal accepted");

        deliveries.reject(deliveries.claim().orElseThrow(), DeliveryFailure.HARDWARE_PRODUCT_INACTIVE);

        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class,
                restore.id())).isEqualTo("FAILED");
        assertThat(deliveries.hasDue()).isFalse();
        var shown = moderation.cases(0).getFirst();
        assertThat(shown.status()).isEqualTo("RESOLVED");
        assertThat(shown.failedAction()).isEqualTo("RESTORE");
        assertThat(shown.failureReason()).isEqualTo("HARDWARE_PRODUCT_INACTIVE");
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
        deliveries.reject(new ModerationDeliveryStore.Pending(pending.id(), pending.caseId(), pending.sourceService(),
                pending.targetType(), pending.targetId(), pending.action(), pending.createdAt(), pending.version() + 1),
                DeliveryFailure.TARGET_REJECTED);
        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class, decision.id()))
                .isEqualTo("PENDING_APPLY");
        deliveries.reject(pending, DeliveryFailure.TARGET_REJECTED);
        assertThat(jdbc.queryForObject("select apply_status from moderation_actions where id=?", String.class, decision.id()))
                .isEqualTo("FAILED");
        assertThat(deliveries.hasDue()).isFalse();
        assertThat(moderation.cases(0).getFirst().failedAction()).isEqualTo("HIDE");
        assertThat(moderation.decide(shown.id(), admin, "ADMIN", Action.DISMISS, "Second review").applyStatus())
                .isEqualTo("PENDING_APPLY");
    }

    private static HardwareModerationSync.AppliedDecision applied(UUID review, Action action, Instant decidedAt) {
        return new HardwareModerationSync.AppliedDecision(UUID.randomUUID(), HARDWARE_REVIEW, review, action, decidedAt);
    }

    private boolean report(TargetType targetType, UUID targetId, UUID authorId, Instant at) {
        return report(UUID.randomUUID(), UUID.randomUUID(), targetType, targetId, authorId, at);
    }

    private boolean report(UUID eventId, UUID reportId, TargetType targetType, UUID targetId, UUID authorId,
            Instant at) {
        return moderation.report(new CommunityModeration.Report(eventId, reportId, ModerationSource.COMMUNITY,
                targetType, targetId, authorId, at, at));
    }

    private void report(ModerationSource source, TargetType targetType, UUID targetId, Instant reportedAt) {
        moderation.report(new CommunityModeration.Report(UUID.randomUUID(), UUID.randomUUID(), source, targetType,
                targetId, UUID.randomUUID(), Instant.now(), reportedAt));
    }
}
