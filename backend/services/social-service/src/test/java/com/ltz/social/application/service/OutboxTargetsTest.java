package com.ltz.social.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.ltz.social.IntegrationTestSupport;
import com.ltz.social.application.port.EventEnvelope;
import com.ltz.social.application.port.SocialEventPublisher;

/** Alıcısı olmayan olaylar bekler; saklama süresi dolan kayıtlar silinir. */
@TestPropertySource(properties = "ltz.social.outbox.adapter=scripted")
@Import(OutboxTargetsTest.BlockOnlyPublisherConfiguration.class)
class OutboxTargetsTest extends IntegrationTestSupport {

    @Autowired
    private OutboxRelay relay;

    @Autowired
    private OutboxCleanup cleanup;

    @BeforeEach
    void cleanOutbox() {
        jdbc.update("delete from outbox_events");
    }

    @Test
    void eventWithoutTargetStaysPendingWithoutBurningAttempts() throws Exception {
        UUID requestId = sendRequestAndGetId(newUser(), newUser());

        assertThat(relay.deliverDue()).isZero();

        assertThat(jdbc.queryForObject("select status || ':' || attempts from outbox_events where aggregate_id = ?",
                String.class, requestId)).isEqualTo("PENDING:0");
    }

    @Test
    void expiredNotificationEventIsDeletedAndFreshOneIsKept() throws Exception {
        UUID old = sendRequestAndGetId(newUser(), newUser());
        UUID fresh = sendRequestAndGetId(newUser(), newUser());
        jdbc.update("update outbox_events set occurred_at = now() - interval '8 days' where aggregate_id = ?", old);

        assertThat(cleanup.deleteExpired()).isEqualTo(1);

        assertThat(jdbc.queryForList("select aggregate_id from outbox_events", UUID.class)).containsExactly(fresh);
    }

    @Test
    void sentEventIsDeletedOnlyAfterRetention() throws Exception {
        UUID requestId = sendRequestAndGetId(newUser(), newUser());
        jdbc.update("update outbox_events set event_type = 'UserBlocked' where aggregate_id = ?", requestId);
        assertThat(relay.deliverDue()).isEqualTo(1);
        assertThat(cleanup.deleteExpired()).isZero();
        jdbc.update("update outbox_events set sent_at = now() - interval '8 days' where aggregate_id = ?", requestId);

        assertThat(cleanup.deleteExpired()).isEqualTo(1);
    }

    static class BlockOnlyPublisher implements SocialEventPublisher {

        private final List<EventEnvelope> delivered = new CopyOnWriteArrayList<>();

        @Override
        public Set<String> deliverableEventTypes() {
            return Set.of("UserBlocked");
        }

        @Override
        public void publish(EventEnvelope envelope) {
            delivered.add(envelope);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class BlockOnlyPublisherConfiguration {

        @Bean
        BlockOnlyPublisher blockOnlyPublisher() {
            return new BlockOnlyPublisher();
        }
    }
}
