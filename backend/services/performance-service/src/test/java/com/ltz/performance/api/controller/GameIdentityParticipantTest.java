package com.ltz.performance.api.controller;

import com.ltz.performance.infrastructure.persistence.PostgresIntegrationSupport;
import com.ltz.performance.infrastructure.security.PerformanceTestAuth;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GAME-26 katılımcı sözleşmesi (Performance). Performance oyuna bağlı kayıtlarını SAYMAZ: hazırlama her zaman PREPARED'dır ve
 * {@code references} sayıları sabit 0'dır. Olumlu token Auth'un gerçek istemci üreticisinden gelir; olumsuz tokenlar yerel imzalıdır.
 * Gerçek Game koordinatörüyle uçtan uca doğrulama {@code ops/game26-integration.mjs} içindedir.
 */
@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
@AutoConfigureMockMvc
class GameIdentityParticipantTest extends PostgresIntegrationSupport {
    private static final String BASE = "/internal/v1/game-identity/operations/";
    private static final String PREPARE = "game-identity:prepare";
    private static final String FINALIZE = "game-identity:finalize";
    private static final String READ = "game-identity:read";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM game_identity_operations");
    }

    @Test
    void prepareAlwaysPreparesAndReportsNoCounts() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        prepare(operation, "REASSIGN", source, target)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contractVersion").value(1))
                .andExpect(jsonPath("$.operationId").value(operation.toString()))
                .andExpect(jsonPath("$.participant").value("performance-service"))
                .andExpect(jsonPath("$.state").value("PREPARED"))
                .andExpect(jsonPath("$.references.length()").value(2))
                .andExpect(jsonPath("$.references[0].gameId").value(source.toString()))
                .andExpect(jsonPath("$.references[0].count").value(0))
                .andExpect(jsonPath("$.references[1].gameId").value(target.toString()))
                .andExpect(jsonPath("$.references[1].count").value(0));
        assertThat(rows(operation)).isEqualTo(1);
    }

    @Test
    void existingPerformanceRecordsBoundToTheGameDoNotRejectThePreparation() throws Exception {
        UUID source = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO performance_sessions(id,user_id,game_id,game_title,source,status,started_at,ended_at,version,
                    created_at,updated_at)
                VALUES (?,?,?,'Oyun','MANUAL','COMPLETED',now() - interval '1 hour',now(),0,now(),now())
                """, UUID.randomUUID(), UUID.randomUUID(), source);

        prepare(UUID.randomUUID(), "SPLIT", source, UUID.randomUUID())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PREPARED"))
                .andExpect(jsonPath("$.references[0].count").value(0));
    }

    @Test
    void prepareIsIdempotentAndRejectsAChangedBody() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());

        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PREPARED"));
        assertThat(rows(operation)).isEqualTo(1);

        prepare(operation, "SPLIT", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        prepare(operation, "REASSIGN", source, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
    }

    @Test
    void finalizeCommitsAndRepeatsTheSameDecisionIdempotently() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());

        finish(operation, "COMMITTED", source, target, 3).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED"))
                .andExpect(jsonPath("$.participant").value("performance-service"))
                .andExpect(jsonPath("$.decisionVersion").value(3));
        finish(operation, "COMMITTED", source, target, 3).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED"));

        finish(operation, "ABORTED", source, target, 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        prepare(operation, "REASSIGN", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        finish(operation, "COMMITTED", source, UUID.randomUUID(), 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
    }

    @Test
    void finalizeAbortsAPreparedOperationAndRefusesALaterCommit() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());

        finish(operation, "ABORTED", source, target, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
        finish(operation, "COMMITTED", source, target, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
    }

    @Test
    void abortWithoutPriorPrepareLeavesATombstoneThatBlocksALatePrepare() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        finish(operation, "ABORTED", source, target, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
        prepare(operation, "REASSIGN", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        finish(operation, "ABORTED", source, target, 2).andExpect(status().isOk());
    }

    @Test
    void commitWithoutPriorPrepareIsRefusedAndStoresNothing() throws Exception {
        UUID operation = UUID.randomUUID();

        finish(operation, "COMMITTED", UUID.randomUUID(), UUID.randomUUID(), 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertThat(rows(operation)).isZero();
    }

    @Test
    void statusReturnsTheStoredOperationAndNotFoundForAnUnknownOne() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());

        read(operation).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PREPARED"))
                .andExpect(jsonPath("$.kind").value("REASSIGN"))
                .andExpect(jsonPath("$.references.length()").value(2));
        finish(operation, "COMMITTED", source, target, 4).andExpect(status().isOk());
        read(operation).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED"))
                .andExpect(jsonPath("$.decisionVersion").value(4));

        read(UUID.randomUUID()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
    }

    @Test
    void invalidBodiesAreRejectedWith400() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID same = UUID.randomUUID();
        String valid = body(1, "REASSIGN", UUID.randomUUID(), UUID.randomUUID());

        call(post(BASE + operation + "/prepare"), PREPARE, body(2, "REASSIGN", UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        call(post(BASE + operation + "/prepare"), PREPARE, body(null, "REASSIGN", UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/prepare"), PREPARE, body(1, "MERGE", UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/prepare"), PREPARE, body(1, null, UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/prepare"), PREPARE, body(1, "REASSIGN", same, same))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/prepare"), PREPARE, body(1, "REASSIGN", null, UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/prepare"), PREPARE, "{not json").andExpect(status().isBadRequest());
        call(post(BASE + "not-a-uuid/prepare"), PREPARE, valid).andExpect(status().isBadRequest());

        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        call(post(BASE + operation + "/finalize"), FINALIZE, finalizeBody("REASSIGN", source, target, "MAYBE", 1))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/finalize"), FINALIZE, finalizeBody("REASSIGN", source, target, "COMMITTED", 0))
                .andExpect(status().isBadRequest());
        call(post(BASE + operation + "/finalize"), FINALIZE, finalizeBody("REASSIGN", source, target, "COMMITTED", null))
                .andExpect(status().isBadRequest());
        assertThat(rows(operation)).isZero();
    }

    @Test
    void concurrentPreparesOfOneOperationCreateASingleRow() throws Exception {
        UUID operation = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        int workers = 6;
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(workers)) {
            var results = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (int i = 0; i < workers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return prepare(operation, "REASSIGN", source, target).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            for (var result : results) {
                assertThat(result.get(30, TimeUnit.SECONDS)).isEqualTo(200);
            }
        }
        assertThat(rows(operation)).isEqualTo(1);
    }

    @Test
    void aLockHeldByAnotherTransactionYieldsServiceUnavailableAndStoresNothing() throws Exception {
        UUID operation = UUID.randomUUID();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var holder = pool.submit(() -> transaction.execute(_ -> {
                jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))::text",
                        String.class, "ltz.game-identity.operation:" + operation);
                locked.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            try {
                prepare(operation, "REASSIGN", UUID.randomUUID(), UUID.randomUUID())
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("GAME_IDENTITY_COORDINATION_UNAVAILABLE"));
            } finally {
                release.countDown();
            }
            holder.get(30, TimeUnit.SECONDS);
        }
        assertThat(rows(operation)).isZero();
    }

    @Test
    void onlyGameWithTheMatchingScopeMayCallTheEndpoints() throws Exception {
        UUID operation = UUID.randomUUID();
        String body = body(1, "REASSIGN", UUID.randomUUID(), UUID.randomUUID());
        String path = BASE + operation + "/prepare";

        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        send(post(path), bearer(PerformanceHistoryIntegrationTest.serviceToken("svc:game-service", PREPARE, UUID.randomUUID(),
                "hardware-service")), body).andExpect(status().isUnauthorized());
        send(post(path), bearer(PerformanceHistoryIntegrationTest.serviceToken("svc:hardware-service", PREPARE, UUID.randomUUID(),
                "performance-service")), body).andExpect(status().isForbidden());
        send(post(path), bearer(PerformanceTestAuth.AUTH.gameIdentityToken(FINALIZE)), body).andExpect(status().isForbidden());
        send(post(BASE + operation + "/finalize"), bearer(PerformanceTestAuth.AUTH.gameIdentityToken(PREPARE)),
                finalizeBody("REASSIGN", UUID.randomUUID(), UUID.randomUUID(), "ABORTED", 1)).andExpect(status().isForbidden());
        send(get(BASE + operation), bearer(PerformanceTestAuth.AUTH.gameIdentityToken(PREPARE)), null)
                .andExpect(status().isForbidden());
        send(post(path), bearer(PerformanceTestAuth.AUTH.token(UUID.randomUUID(), "ADMIN")), body)
                .andExpect(status().isUnauthorized());
        assertThat(rows(operation)).isZero();
    }

    // ---------- yardımcılar ----------

    private int rows(UUID operation) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE operation_id = ?",
                Integer.class, operation);
        return count == null ? 0 : count;
    }

    private ResultActions prepare(UUID operation, String kind, UUID source, UUID target) throws Exception {
        return call(post(BASE + operation + "/prepare"), PREPARE, body(1, kind, source, target));
    }

    private ResultActions finish(UUID operation, String decision, UUID source, UUID target, Integer version) throws Exception {
        return call(post(BASE + operation + "/finalize"), FINALIZE, finalizeBody("REASSIGN", source, target, decision, version));
    }

    private ResultActions read(UUID operation) throws Exception {
        return call(get(BASE + operation), READ, null);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String scope, String json) throws Exception {
        return send(request, bearer(PerformanceTestAuth.AUTH.gameIdentityToken(scope)), json);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String authorization, String json) throws Exception {
        request.header("Authorization", authorization);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String body(Integer contractVersion, String kind, UUID source, UUID target) {
        return "{" + (contractVersion == null ? "" : "\"contractVersion\":" + contractVersion + ",")
                + (kind == null ? "" : "\"kind\":\"" + kind + "\",")
                + (source == null ? "" : "\"sourceGameId\":\"" + source + "\",") + "\"targetGameId\":\"" + target + "\"}";
    }

    private static String finalizeBody(String kind, UUID source, UUID target, String decision, Integer version) {
        return "{\"contractVersion\":1,\"kind\":\"" + kind + "\",\"sourceGameId\":\"" + source + "\",\"targetGameId\":\""
                + target + "\",\"decision\":\"" + decision + "\""
                + (version == null ? "" : ",\"decisionVersion\":" + version) + "}";
    }
}
