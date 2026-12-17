package com.ltz.admin;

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

@SpringBootTest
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
}
