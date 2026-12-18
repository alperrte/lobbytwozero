package com.ltz.admin.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.ltz.admin.IntegrationTestSupport;

/**
 * COM-16: community-service {@code ContentReported} v1 olayının alındı kaydı. Zarf community-service
 * {@code ReportService} + {@code OutboxDispatcher} gövdesiyle aynıdır. Moderasyon durumu Admin'de tutulmaz.
 */
class ContentReportIngestTest extends IntegrationTestSupport {

    private final UUID report = UUID.randomUUID();
    private final UUID post = UUID.randomUUID();

    private static String communityToken() {
        return serviceBearer("community-service", "events:ingest", UnaryOperator.identity());
    }

    private Map<String, Object> reported(UUID eventId, UUID reportId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("reportId", reportId.toString());
        payload.put("targetType", "POST");
        payload.put("targetId", post.toString());
        payload.put("targetAuthorId", UUID.randomUUID().toString());
        payload.put("reporterId", UUID.randomUUID().toString());
        payload.put("reason", "SPAM");
        payload.put("detail", "kişisel serbest metin");
        payload.put("reportedAt", "2026-12-18T10:15:30.123456Z");
        Map<String, Object> envelope = new HashMap<>();
        envelope.put("eventId", eventId.toString());
        envelope.put("eventType", "ContentReported");
        envelope.put("eventVersion", 1);
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("producer", "community-service");
        envelope.put("aggregateId", reportId.toString());
        envelope.put("payload", payload);
        return envelope;
    }

    private Map<String, Object> reported() {
        return reported(UUID.randomUUID(), report);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> withPayload(Map<String, Object> envelope, String key, Object value) {
        Map<String, Object> payload = new HashMap<>((Map<String, Object>) envelope.get("payload"));
        payload.put(key, value);
        Map<String, Object> changed = new HashMap<>(envelope);
        changed.put("payload", payload);
        return changed;
    }

    private int receipts(UUID reportId) {
        Integer rows = jdbc.queryForObject("select count(*) from content_report_receipts where report_id = ?",
                Integer.class, reportId);
        return rows == null ? 0 : rows;
    }

    private int remembered(Map<String, Object> envelope) {
        Integer rows = jdbc.queryForObject("select count(*) from inbox_events where event_id = ?::uuid",
                Integer.class, envelope.get("eventId"));
        return rows == null ? 0 : rows;
    }

    @Test
    void reportIsRecordedWithoutPersonalData() throws Exception {
        ingest(communityToken(), reported()).andExpect(status().isNoContent());

        Map<String, Object> row = jdbc.queryForMap("select * from content_report_receipts where report_id = ?",
                report);
        assertThat(row).containsEntry("source_service", "community-service")
                .containsEntry("target_type", "POST")
                .containsEntry("target_id", post)
                .containsEntry("reason", "SPAM")
                .containsOnlyKeys("report_id", "source_service", "target_type", "target_id", "reason",
                        "reported_at", "source_event_id", "received_at");
    }

    @Test
    void redeliveredEventAndRepeatedReportAreRecordedOnce() throws Exception {
        Map<String, Object> event = reported();

        ingest(communityToken(), event).andExpect(status().isNoContent());
        ingest(communityToken(), event).andExpect(status().isNoContent());
        ingest(communityToken(), reported()).andExpect(status().isNoContent());

        assertThat(receipts(report)).isEqualTo(1);
    }

    @Test
    void brokenPayloadIsRejectedWithoutSideEffects() throws Exception {
        Map<String, Object> otherAggregate = new HashMap<>(reported());
        otherAggregate.put("aggregateId", UUID.randomUUID().toString());
        Map<String, Object> badTarget = withPayload(reported(), "targetType", "FORUM");
        Map<String, Object> badReason = withPayload(reported(), "reason", "spam");
        Map<String, Object> badTime = withPayload(reported(), "reportedAt", "dün");
        Map<String, Object> badId = withPayload(reported(), "targetId", "not-a-uuid-but-36-characters-long!!");

        for (Map<String, Object> broken : List.of(otherAggregate, badTarget, badReason, badTime, badId)) {
            ingest(communityToken(), broken).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_EVENT"));
            assertThat(remembered(broken)).isZero();
        }
        assertThat(receipts(report)).isZero();
    }

    @Test
    void unsupportedEventOrVersionIsRefusedSoTheProducerKeepsIt() throws Exception {
        Map<String, Object> liked = new HashMap<>(reported());
        liked.put("eventType", "PostLiked");
        Map<String, Object> nextVersion = new HashMap<>(reported());
        nextVersion.put("eventVersion", 2);

        ingest(communityToken(), liked).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_EVENT"));
        ingest(communityToken(), nextVersion).andExpect(status().isUnprocessableContent());

        assertThat(receipts(report)).isZero();
    }

    @Test
    void onlyTheCommunityServiceTokenWithTheIngestScopeIsAccepted() throws Exception {
        Map<String, Object> event = reported();
        Map<String, Object> forged = new HashMap<>(event);
        forged.put("producer", "review-service");

        ingest(serviceBearer("review-service", "events:ingest", UnaryOperator.identity()), event)
                .andExpect(status().isForbidden());
        ingest(serviceBearer("review-service", "events:ingest", UnaryOperator.identity()), forged)
                .andExpect(status().isUnprocessableContent());
        ingest(serviceBearer("community-service", "account:read", UnaryOperator.identity()), event)
                .andExpect(status().isForbidden());
        ingest(serviceBearer("community-service", "events:ingest", claims -> claims.audience("notification-service")),
                event).andExpect(status().isUnauthorized());
        ingest(serviceBearer("community-service", "events:ingest",
                claims -> claims.expirationTime(Date.from(Instant.now().plusSeconds(600)))), event)
                .andExpect(status().isUnauthorized());
        ingest(userBearer(UUID.randomUUID()), event).andExpect(status().isUnauthorized());
        mockMvc.perform(post(EVENTS)
                .contentType("application/json").content("{}")).andExpect(status().isUnauthorized());

        assertThat(receipts(report)).isZero();
    }

    @Test
    void everythingElseIsClosed() throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports").header(HttpHeaders.AUTHORIZATION, communityToken()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/internal/v1/accounts/{id}", UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, communityToken())).andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
