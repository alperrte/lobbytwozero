package com.ltz.review.api.controller;

import com.ltz.review.application.port.GameIdentityDecisionPort;
import com.ltz.review.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.review.application.service.AccountErasureService;
import com.ltz.review.application.service.GameIdentityDecisionResolver;
import com.ltz.review.application.service.RatingWriter;
import com.ltz.review.application.service.RecommendationWriter;
import com.ltz.review.application.service.ReviewWriter;
import com.ltz.review.domain.exception.GameIdentityException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GAME-26 katılımcı sözleşmesi: gerçek PostgreSQL/Flyway, gerçek güvenlik zinciri (imza/JWKS/audience/subject/scope) ve gerçek
 * yazma engeli. Game'e giden karar sorgusu {@link GameIdentityDecisionPort} sahte nesnesidir (gerçek HTTP istemcisi ayrı testtedir).
 */
@SpringBootTest(properties = {"logging.level.root=WARN", "ltz.review.outbox.relay-enabled=false",
        "ltz.review.game-identity.resolver.enabled=false", "ltz.review.game-identity.resolver.grace=PT0S"})
class GameIdentityParticipantTest {
    private static final KeyPair KEYS = keys();
    private static final HttpServer JWKS = jwks();
    private static final String BASE = "/internal/v1/game-identity/operations/";
    private static final UUID SOURCE = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TARGET = UUID.fromString("10000000-0000-4000-8000-000000000002");

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private RatingWriter ratings;
    @Autowired private ReviewWriter reviews;
    @Autowired private RecommendationWriter recommendations;
    @Autowired private AccountErasureService erasure;
    @Autowired private GameIdentityDecisionResolver resolver;
    @MockitoBean private GameIdentityDecisionPort game;
    private MockMvc mvc;

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("ltz.security.jwt.jwk-set-uri", () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks");
    }

    @AfterAll static void stop() { JWKS.stop(0); }

    /** Veritabanı güvenliği {@code DisposableDatabaseInitializer} ile sağlanır: yalnız izole test DB'si kabul edilir. */
    @BeforeEach void clean() {
        for (String table : List.of("game_identity_operations", "review_moderation_actions", "review_reports", "review_likes", "reviews",
                "game_ratings", "game_recommendations", "review_user_summary_outbox"))
            jdbc.update("DELETE FROM " + table);
        reset(game);
        when(game.decision(any())).thenReturn(Optional.empty());
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private void rating(UUID gameId) { ratings.put(UUID.randomUUID(), gameId, java.math.BigDecimal.valueOf(4)); }

    private long references() {
        return jdbc.queryForObject("SELECT (SELECT count(*) FROM game_ratings) + (SELECT count(*) FROM reviews)"
                + " + (SELECT count(*) FROM game_recommendations)", Long.class);
    }

    // ---- HTTP sözleşmesi ----

    @Test void prepareWithoutReferencesBlocksAndIsIdempotent() throws Exception {
        UUID operation = UUID.randomUUID();
        for (int attempt = 0; attempt < 2; attempt++)
            prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk())
                    .andExpect(jsonPath("$.participant").value("review-service")).andExpect(jsonPath("$.state").value("PREPARED"))
                    .andExpect(jsonPath("$.references.length()").value(2)).andExpect(jsonPath("$.references[0].count").value(0))
                    .andExpect(jsonPath("$.references[1].count").value(0));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
        read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PREPARED"));
    }

    @Test void existingReferenceOnEitherGameIsRejectedAndRecorded() throws Exception {
        rating(TARGET);
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
        read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"))
                .andExpect(jsonPath("$.references[1].count").value(1));
        assertFalse(blocked(SOURCE) || blocked(TARGET), "Reddeden katılımcıda gereksiz engel kalmamalı.");
        rating(SOURCE); // engel yok
        finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ABORTED"));
    }

    @Test void softDeletedReviewAndEveryReferenceTableCountAsReferences() throws Exception {
        UUID user = UUID.randomUUID();
        var review = reviews.create(user, SOURCE, "Silinmiş olsa da kayıt fiziksel olarak durur.");
        reviews.delete(user, review.id(), review.version());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM reviews WHERE game_id = ? AND status = 'DELETED'", Integer.class, SOURCE));
        prepare(UUID.randomUUID(), "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
        recommendations.put(UUID.randomUUID(), TARGET, false);
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", UUID.randomUUID(), TARGET).andExpect(status().isConflict());
        read(operation).andExpect(jsonPath("$.references[1].count").value(1));
    }

    @Test void differentBodyForSameOperationIsConflictAndOriginalSurvives() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        prepare(operation, "SPLIT", SOURCE, TARGET).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        prepare(operation, "REASSIGN", SOURCE, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        read(operation).andExpect(jsonPath("$.state").value("PREPARED")).andExpect(jsonPath("$.kind").value("REASSIGN"));
    }

    @Test void abortBeforePrepareLeavesTombstoneSoLatePrepareCannotBlock() throws Exception {
        UUID operation = UUID.randomUUID();
        finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ABORTED"));
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertFalse(blocked(SOURCE));
        finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk()); // tekrar aynı terminal sonuç
        finish(operation, "COMMITTED", SOURCE, TARGET, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
    }

    @Test void commitIsOnlyAcceptedForPreparedParticipantAndIsFinal() throws Exception {
        UUID unknown = UUID.randomUUID();
        finish(unknown, "COMMITTED", SOURCE, TARGET, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE operation_id = ?", Integer.class, unknown));

        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        finish(operation, "COMMITTED", SOURCE, TARGET, 3).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("COMMITTED"));
        finish(operation, "COMMITTED", SOURCE, TARGET, 3).andExpect(status().isOk());
        finish(operation, "ABORTED", SOURCE, TARGET, 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertFalse(blocked(SOURCE), "Kesin karardan sonra engel kalkar.");
        read(operation).andExpect(jsonPath("$.state").value("COMMITTED")).andExpect(jsonPath("$.decisionVersion").value(3));
    }

    @Test void finalizeWithMismatchedBodyIsConflict() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        finish(operation, "ABORTED", SOURCE, UUID.randomUUID(), 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        assertTrue(blocked(SOURCE), "Uyumsuz karar engeli kaldırmamalı.");
    }

    @Test void overlappingSecondOperationIsRejectedWhileFirstIsOpen() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        prepare(first, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        prepare(second, "SPLIT", TARGET, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        read(second).andExpect(jsonPath("$.state").value("REJECTED"));
        assertTrue(blocked(TARGET));
        finish(first, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
        assertFalse(blocked(TARGET));
    }

    @Test void unknownOperationStatusIsNotFound() throws Exception {
        read(UUID.randomUUID()).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
    }

    @Test void invalidBodiesAreBadRequest() throws Exception {
        UUID operation = UUID.randomUUID();
        for (String json : List.of(
                body(2, "REASSIGN", SOURCE, TARGET), body(1, "MERGE", SOURCE, TARGET), body(1, null, SOURCE, TARGET),
                body(1, "REASSIGN", SOURCE, SOURCE), body(1, "REASSIGN", null, TARGET),
                "{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"x\",\"targetGameId\":\"y\"}",
                "{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"" + SOURCE + "\",\"targetGameId\":\"" + TARGET + "\",\"extra\":1}"))
            call(post(BASE + operation + "/prepare"), "game-identity:prepare", json).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        call(post(BASE + "not-a-uuid/prepare"), "game-identity:prepare", body(1, "REASSIGN", SOURCE, TARGET))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        call(post(BASE + operation + "/finalize"), "game-identity:finalize",
                finalizeBody("REASSIGN", SOURCE, TARGET, "MAYBE", 1)).andExpect(status().isBadRequest());
        call(post(BASE + operation + "/finalize"), "game-identity:finalize",
                finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 0)).andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
    }

    // ---- Kimlik doğrulama / yetki ----

    @Test void onlyGameServiceTokenWithTheExactScopeIsAccepted() throws Exception {
        UUID operation = UUID.randomUUID();
        String json = body(1, "REASSIGN", SOURCE, TARGET);
        mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isUnauthorized());
        // Başka servis, doğru kapsamla bile yetkisizdir.
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").subject("svc:community-service"), json).andExpect(status().isForbidden());
        // Yanlış / başka uç kapsamı, kapsamsız, ADMIN rolü, scp yedeği.
        for (var claims : List.of(claims("game-identity:finalize"), claims("game-identity:read"), claims("game-references:read"),
                claims("account:erase"), claims("game-identity:decision:read"),
                claims(null).claim("roles", List.of("ADMIN")).claim("scp", List.of("game-identity:prepare"))))
            send(post(BASE + operation + "/prepare"), claims, json).andExpect(status().isForbidden());
        // Başka hedef servis audience'ı, çoklu audience ve kullanıcı token'ı.
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").audience("library-service"), json).andExpect(status().isUnauthorized());
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").audience(List.of("review-service", "library-service")), json)
                .andExpect(status().isUnauthorized());
        var user = new JWSHeader.Builder(JWSAlgorithm.RS256).type(new JOSEObjectType("at+jwt")).keyID("identity-test").build();
        mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json)
                .header("Authorization", "Bearer " + sign(claims("game-identity:prepare").audience("ltz-api").subject(UUID.randomUUID().toString())
                        .claim("roles", List.of("ADMIN")), user))).andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class), "Reddedilen çağrı veri yazmamalı.");
        // Her uç yalnız kendi kapsamını kabul eder.
        send(post(BASE + operation + "/finalize"), claims("game-identity:prepare"), finalizeBody("REASSIGN", SOURCE, TARGET, "ABORTED", 1))
                .andExpect(status().isForbidden());
        send(get(BASE + operation), claims("game-identity:finalize"), null).andExpect(status().isForbidden());
    }

    // ---- Yazma engeli ----

    @Test void everyReferenceCreatingPathIsRefusedUntilTheDecisionAndUnrelatedGamesAreFree() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        for (UUID blocked : List.of(SOURCE, TARGET)) {
            for (Runnable path : List.<Runnable>of(() -> ratings.put(UUID.randomUUID(), blocked, java.math.BigDecimal.valueOf(5)),
                    () -> recommendations.put(UUID.randomUUID(), blocked, true),
                    () -> reviews.create(UUID.randomUUID(), blocked, "Engelli oyuna inceleme yazılamaz."))) {
                var error = assertThrows(GameIdentityException.class, path::run);
                assertEquals(409, error.status());
                assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
            }
        }
        assertEquals(0, references());
        rating(UUID.randomUUID()); // ilgisiz oyun serbest
        finish(operation, "ABORTED", SOURCE, TARGET, 1).andExpect(status().isOk());
        rating(SOURCE);
        assertEquals(2, references());
    }

    @Test void referenceReducingPathsAreNotBlockedByAnOpenOperation() throws Exception {
        UUID user = UUID.randomUUID();
        UUID unrelated = UUID.randomUUID();
        var review = reviews.create(user, unrelated, "Silme yolu engellenmemeli ve sayıyı yalnız azaltmalı.");
        ratings.put(user, unrelated, java.math.BigDecimal.valueOf(3));
        prepare(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        reviews.delete(user, review.id(), review.version()); // engel yalnız yeni ilişkiyi durdurur
        erasure.erase(user); // hesap silme referansları azaltır ve açık operasyonda da çalışır
        assertEquals(0, references());
        assertTrue(blocked(SOURCE), "Silme işlemleri engeli kaldırmamalı.");
    }

    @Test void prepareAndNewWriteNeverBothSucceedUnderRace() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 25; round++) {
                jdbc.update("DELETE FROM game_identity_operations");
                jdbc.update("DELETE FROM game_ratings");
                UUID source = UUID.randomUUID();
                UUID target = UUID.randomUUID();
                UUID operation = UUID.randomUUID();
                var start = new CountDownLatch(1);
                var write = pool.submit(() -> {
                    start.await();
                    try {
                        rating(source);
                        return true;
                    } catch (GameIdentityException _) {
                        return false;
                    }
                });
                var prepare = pool.submit(() -> {
                    start.await();
                    return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer " + sign(claims("game-identity:prepare"), header()))
                            .content(body(1, "REASSIGN", source, target))).andReturn().getResponse().getStatus() == 200;
                });
                start.countDown();
                boolean written = write.get(15, TimeUnit.SECONDS);
                boolean prepared = prepare.get(15, TimeUnit.SECONDS);
                assertFalse(written && prepared, "Yazma ve hazırlama birlikte başarılı olamaz (tur " + round + ").");
                assertTrue(written || prepared, "İkisi de başarısız olamaz; yazma ya sayıldı ya engellendi (tur " + round + ").");
            }
        }
    }

    @Test void twoConcurrentPreparesOnTheSameGameYieldExactlyOnePrepared() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 15; round++) {
                jdbc.update("DELETE FROM game_identity_operations");
                UUID shared = UUID.randomUUID();
                var start = new CountDownLatch(1);
                var first = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), shared, UUID.randomUUID()));
                var second = pool.submit(() -> prepareStatus(start, UUID.randomUUID(), UUID.randomUUID(), shared));
                start.countDown();
                int a = first.get(15, TimeUnit.SECONDS);
                int b = second.get(15, TimeUnit.SECONDS);
                assertEquals(List.of(200, 409), List.of(Math.min(a, b), Math.max(a, b)), "Tur " + round);
                assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE state = 'PREPARED'", Integer.class));
            }
        }
    }

    private int prepareStatus(CountDownLatch start, UUID operation, UUID source, UUID target) throws Exception {
        start.await();
        return mvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + sign(claims("game-identity:prepare"), header())).content(body(1, "REASSIGN", source, target)))
                .andReturn().getResponse().getStatus();
    }

    // ---- Kurtarma ----

    @Test void recoveryNeverReleasesTheBlockWithoutAConfirmedMatchingDecision() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        // PENDING / 404 / erişilemez: port boş döner.
        assertEquals(0, resolver.resolveOpenOperations());
        assertTrue(blocked(SOURCE) && blocked(TARGET));
        // Gövde uyuşmazlığı, bu servisi içermeyen katılımcı listesi ve başka operasyon kimliği engeli kaldırmaz.
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "SPLIT", SOURCE, TARGET,
                List.of("review-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "REASSIGN", SOURCE, TARGET,
                List.of("library-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(UUID.randomUUID(), "REASSIGN", SOURCE, TARGET,
                List.of("review-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        assertTrue(blocked(SOURCE));
    }

    @Test void recoveryAppliesGamesAbortAndCommitDecisions() throws Exception {
        UUID aborted = UUID.randomUUID();
        UUID committed = UUID.randomUUID();
        UUID otherSource = UUID.randomUUID();
        UUID otherTarget = UUID.randomUUID();
        prepare(aborted, "REASSIGN", SOURCE, TARGET).andExpect(status().isOk());
        prepare(committed, "SPLIT", otherSource, otherTarget).andExpect(status().isOk());
        when(game.decision(aborted)).thenReturn(Optional.of(new GameDecision(aborted, "REASSIGN", SOURCE, TARGET,
                List.of("review-service", "library-service"), "ABORTED", 2)));
        when(game.decision(committed)).thenReturn(Optional.of(new GameDecision(committed, "SPLIT", otherSource, otherTarget,
                List.of("review-service"), "COMMITTED", 1)));
        assertEquals(2, resolver.resolveOpenOperations());
        assertFalse(blocked(SOURCE) || blocked(TARGET) || blocked(otherSource) || blocked(otherTarget));
        read(aborted).andExpect(jsonPath("$.state").value("ABORTED")).andExpect(jsonPath("$.decisionVersion").value(2));
        read(committed).andExpect(jsonPath("$.state").value("COMMITTED"));
        assertEquals(0, resolver.resolveOpenOperations(), "Terminal kayıtlar yeniden sorgulanmaz.");
    }

    // ---- Yardımcılar ----

    private boolean blocked(UUID gameId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARED'"
                + " AND (source_game_id = ? OR target_game_id = ?))", Boolean.class, gameId, gameId));
    }

    private ResultActions prepare(UUID operation, String kind, UUID source, UUID target) throws Exception {
        return call(post(BASE + operation + "/prepare"), "game-identity:prepare", body(1, kind, source, target));
    }

    private ResultActions finish(UUID operation, String decision, UUID source, UUID target, int version) throws Exception {
        return call(post(BASE + operation + "/finalize"), "game-identity:finalize", finalizeBody("REASSIGN", source, target, decision, version));
    }

    private ResultActions read(UUID operation) throws Exception { return call(get(BASE + operation), "game-identity:read", null); }

    private ResultActions call(MockHttpServletRequestBuilder request, String scope, String json) throws Exception {
        return send(request, claims(scope), json);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, JWTClaimsSet.Builder claims, String json) throws Exception {
        request.header("Authorization", "Bearer " + sign(claims, header()));
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private static String body(Integer contractVersion, String kind, UUID source, UUID target) {
        return "{" + (contractVersion == null ? "" : "\"contractVersion\":" + contractVersion + ",")
                + (kind == null ? "" : "\"kind\":\"" + kind + "\",")
                + (source == null ? "" : "\"sourceGameId\":\"" + source + "\",")
                + "\"targetGameId\":\"" + target + "\"}";
    }

    private static String finalizeBody(String kind, UUID source, UUID target, String decision, int version) {
        return "{\"contractVersion\":1,\"kind\":\"" + kind + "\",\"sourceGameId\":\"" + source + "\",\"targetGameId\":\"" + target
                + "\",\"decision\":\"" + decision + "\",\"decisionVersion\":" + version + "}";
    }

    private static JWSHeader header() {
        return new JWSHeader.Builder(JWSAlgorithm.RS256).type(new JOSEObjectType("svc+jwt")).keyID("identity-test").build();
    }

    private static JWTClaimsSet.Builder claims(String scope) {
        Instant now = Instant.now();
        var builder = new JWTClaimsSet.Builder().issuer("ltz-auth").audience("review-service").subject("svc:game-service")
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(30)))
                .jwtID(UUID.randomUUID().toString());
        return scope == null ? builder : builder.claim("scope", scope);
    }

    private static String sign(JWTClaimsSet.Builder claims, JWSHeader header) throws Exception {
        var jwt = new SignedJWT(header, claims.build());
        jwt.sign(new RSASSASigner(KEYS.getPrivate()));
        return jwt.serialize();
    }

    private static KeyPair keys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(3072);
            return generator.generateKeyPair();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static HttpServer jwks() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            var key = new RSAKey.Builder((java.security.interfaces.RSAPublicKey) KEYS.getPublic()).keyID("identity-test").build();
            byte[] body = new JWKSet(List.of(key)).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }
}
