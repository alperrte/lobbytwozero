package com.ltz.lfp.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.ltz.lfp.IntegrationTestSupport;
import com.ltz.lfp.application.port.GameIdentityDecisionPort;
import com.ltz.lfp.application.port.GameIdentityDecisionPort.GameDecision;
import com.ltz.lfp.application.service.GameIdentityDecisionResolver;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * GAME-26 katılımcı sözleşmesi (LFP): gerçek PostgreSQL/Flyway, gerçek güvenlik zinciri (imza/JWKS/audience/subject/scope) ve gerçek
 * yazma engeli (ilan oluşturma). Game'e giden karar sorgusu {@link GameIdentityDecisionPort} sahte nesnesidir (gerçek HTTP istemcisi
 * ayrı testtedir).
 */
@TestPropertySource(properties = {"ltz.lfp.game-identity.resolver.enabled=false", "ltz.lfp.game-identity.resolver.grace=PT0S"})
class GameIdentityParticipantTest extends IntegrationTestSupport {

    private static final String BASE = "/internal/v1/game-identity/operations/";
    private static final String GAME_SERVICE_TYPE_SCOPE = "scope";

    @Autowired
    private GameIdentityDecisionResolver resolver;
    @MockitoBean
    private GameIdentityDecisionPort game;
    private UUID source;
    private UUID target;

    @BeforeEach
    void clean() {
        String database = jdbc.queryForObject("SELECT current_database()", String.class);
        assertFalse(database.equals("lfp_db") || database.equals("lfp-service"),
                "Veri temizliği yalnız geçici test veritabanında çalışır.");
        jdbc.update("DELETE FROM game_identity_operations");
        jdbc.update("DELETE FROM lfp_listings");
        reset(game);
        when(game.decision(any())).thenReturn(Optional.empty());
        source = games.addGame("Kaynak Oyun");
        target = games.addGame("Hedef Oyun");
    }

    // ---- HTTP sözleşmesi ----

    @Test
    void prepareWithoutReferencesBlocksAndIsIdempotent() throws Exception {
        UUID operation = UUID.randomUUID();
        for (int attempt = 0; attempt < 2; attempt++) {
            prepare(operation, "REASSIGN", source, target).andExpect(status().isOk())
                    .andExpect(jsonPath("$.participant").value("lfp-service"))
                    .andExpect(jsonPath("$.state").value("PREPARED"))
                    .andExpect(jsonPath("$.references.length()").value(2))
                    .andExpect(jsonPath("$.references[0].count").value(0))
                    .andExpect(jsonPath("$.references[1].count").value(0));
        }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
        read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PREPARED"));
        assertTrue(blocked(source) && blocked(target));
    }

    @Test
    void existingListingOnEitherGameIsRejectedAndRecorded() throws Exception {
        openListing(newUser(), listingBody(target));
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
        read(operation).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"))
                .andExpect(jsonPath("$.references[1].count").value(1));
        assertFalse(blocked(source) || blocked(target), "Reddeden katılımcıda gereksiz engel kalmamalı.");
        openListing(newUser(), listingBody(source)); // engel yok
        finish(operation, "ABORTED", source, target, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM lfp_listings", Integer.class), "Kullanıcı verisi korunur.");
    }

    @Test
    void closedListingsStillCountAsReferencesAndSnapshotsAreNotRewritten() throws Exception {
        UUID owner = newUser();
        UUID listing = openListing(owner, listingBody(source));
        closeListing(owner, listing).andExpect(status().is2xxSuccessful());
        String titleBefore = jdbc.queryForObject("SELECT game_title_snapshot FROM lfp_listings", String.class);
        prepare(UUID.randomUUID(), "SPLIT", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
        assertEquals(source, jdbc.queryForObject("SELECT game_id FROM lfp_listings", UUID.class), "İlan başka oyuna taşınmaz.");
        assertEquals(titleBefore, jdbc.queryForObject("SELECT game_title_snapshot FROM lfp_listings", String.class));
    }

    @Test
    void differentBodyForSameOperationIsConflictAndOriginalSurvives() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        prepare(operation, "SPLIT", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        prepare(operation, "REASSIGN", source, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        read(operation).andExpect(jsonPath("$.state").value("PREPARED")).andExpect(jsonPath("$.kind").value("REASSIGN"));
    }

    @Test
    void abortBeforePrepareLeavesTombstoneSoLatePrepareCannotBlock() throws Exception {
        UUID operation = UUID.randomUUID();
        finish(operation, "ABORTED", source, target, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
        prepare(operation, "REASSIGN", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertFalse(blocked(source));
        finish(operation, "ABORTED", source, target, 1).andExpect(status().isOk());
        finish(operation, "COMMITTED", source, target, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
    }

    @Test
    void commitIsOnlyAcceptedForPreparedParticipantAndIsFinal() throws Exception {
        UUID unknown = UUID.randomUUID();
        finish(unknown, "COMMITTED", source, target, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE operation_id = ?",
                Integer.class, unknown));

        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        finish(operation, "COMMITTED", source, target, 3).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED"));
        finish(operation, "COMMITTED", source, target, 3).andExpect(status().isOk());
        finish(operation, "ABORTED", source, target, 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_DECISION_CONFLICT"));
        assertFalse(blocked(source), "Kesin karardan sonra engel kalkar.");
        read(operation).andExpect(jsonPath("$.state").value("COMMITTED")).andExpect(jsonPath("$.decisionVersion").value(3));
    }

    @Test
    void finalizeWithMismatchedBodyIsConflict() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        finish(operation, "ABORTED", source, UUID.randomUUID(), 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_CONFLICT"));
        assertTrue(blocked(source), "Uyumsuz karar engeli kaldırmamalı.");
    }

    @Test
    void overlappingSecondOperationIsRejectedWhileFirstIsOpen() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        prepare(first, "REASSIGN", source, target).andExpect(status().isOk());
        prepare(second, "SPLIT", target, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        read(second).andExpect(jsonPath("$.state").value("REJECTED"));
        assertTrue(blocked(target));
        finish(first, "ABORTED", source, target, 1).andExpect(status().isOk());
        assertFalse(blocked(target));
    }

    @Test
    void unknownOperationStatusIsNotFound() throws Exception {
        read(UUID.randomUUID()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
    }

    @Test
    void invalidBodiesAreBadRequest() throws Exception {
        UUID operation = UUID.randomUUID();
        for (String json : List.of(body(2, "REASSIGN", source, target), body(1, "MERGE", source, target),
                body(1, null, source, target), body(1, "REASSIGN", source, source), body(1, "REASSIGN", null, target),
                "{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"x\",\"targetGameId\":\"y\"}",
                "{\"contractVersion\":1,\"kind\":\"REASSIGN\",\"sourceGameId\":\"" + source + "\",\"targetGameId\":\""
                        + target + "\",\"extra\":1}")) {
            call(post(BASE + operation + "/prepare"), "game-identity:prepare", json).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        }
        call(post(BASE + "not-a-uuid/prepare"), "game-identity:prepare", body(1, "REASSIGN", source, target))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        call(post(BASE + operation + "/finalize"), "game-identity:finalize",
                finalizeBody("REASSIGN", source, target, "MAYBE", 1)).andExpect(status().isBadRequest());
        call(post(BASE + operation + "/finalize"), "game-identity:finalize",
                finalizeBody("REASSIGN", source, target, "ABORTED", 0)).andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class));
    }

    // ---- Kimlik doğrulama / yetki ----

    @Test
    void onlyGameServiceTokenWithTheExactScopeIsAccepted() throws Exception {
        UUID operation = UUID.randomUUID();
        String json = body(1, "REASSIGN", source, target);
        mockMvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isUnauthorized());
        // Başka servis, doğru kapsamla bile yetkisizdir.
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").subject("svc:event-service"), json)
                .andExpect(status().isForbidden());
        // Yanlış / başka uç kapsamı, kapsamsız, ADMIN rolü, scp yedeği.
        for (var claims : List.of(claims("game-identity:finalize"), claims("game-identity:read"),
                claims("game-references:read"), claims("account:erase"), claims("game-identity:decision:read"),
                claims(null).claim("roles", List.of("ADMIN")).claim("scp", List.of("game-identity:prepare")))) {
            send(post(BASE + operation + "/prepare"), claims, json).andExpect(status().isForbidden());
        }
        // Başka hedef servis audience'ı, çoklu audience ve kullanıcı token'ı.
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").audience("review-service"), json)
                .andExpect(status().isUnauthorized());
        send(post(BASE + operation + "/prepare"),
                claims("game-identity:prepare").audience(List.of("lfp-service", "review-service")), json)
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json)
                .header(HttpHeaders.AUTHORIZATION, bearer(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + operation + "/prepare").contentType(MediaType.APPLICATION_JSON).content(json)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(UUID.randomUUID(),
                        builder -> builder.claim("roles", List.of("ADMIN")))))
                .andExpect(status().isUnauthorized());
        // Yanlış issuer ve süresi dolmuş token reddedilir.
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").issuer("evil-issuer"), json)
                .andExpect(status().isUnauthorized());
        Instant past = Instant.now().minusSeconds(3600);
        send(post(BASE + operation + "/prepare"), claims("game-identity:prepare").issueTime(Date.from(past.minusSeconds(30)))
                .notBeforeTime(Date.from(past.minusSeconds(30))).expirationTime(Date.from(past)), json)
                .andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations", Integer.class),
                "Reddedilen çağrı veri yazmamalı.");
        // Her uç yalnız kendi kapsamını kabul eder.
        send(post(BASE + operation + "/finalize"), claims("game-identity:prepare"),
                finalizeBody("REASSIGN", source, target, "ABORTED", 1)).andExpect(status().isForbidden());
        send(get(BASE + operation), claims("game-identity:finalize"), null).andExpect(status().isForbidden());
    }

    @Test
    void accountErasureTokenCannotReachTheGameIdentityEndpoints() throws Exception {
        send(post(BASE + UUID.randomUUID() + "/prepare"), claims("account:erase").subject("svc:auth-service"),
                body(1, "REASSIGN", source, target)).andExpect(status().isForbidden());
    }

    // ---- Yazma engeli ----

    @Test
    void creatingAListingOnABlockedGameIsRefusedUntilTheDecisionAndUnrelatedGamesAreFree() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        for (UUID blocked : List.of(source, target)) {
            createListing(newUser(), listingBody(blocked)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM lfp_listings", Integer.class));
        openListing(newUser(), listingBody(games.addGame("İlgisiz Oyun"))); // ilgisiz oyun serbest
        finish(operation, "ABORTED", source, target, 1).andExpect(status().isOk());
        openListing(newUser(), listingBody(source));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM lfp_listings", Integer.class));
    }

    @Test
    void prepareAndNewListingNeverBothSucceedUnderRace() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 25; round++) {
                jdbc.update("DELETE FROM game_identity_operations");
                jdbc.update("DELETE FROM lfp_listings");
                UUID raceSource = games.addGame("Yarış Kaynak " + round);
                UUID raceTarget = games.addGame("Yarış Hedef " + round);
                UUID operation = UUID.randomUUID();
                UUID owner = newUser();
                var start = new CountDownLatch(1);
                var write = pool.submit(() -> {
                    start.await();
                    return createListing(owner, listingBody(raceSource)).andReturn().getResponse().getStatus() == 201;
                });
                var prepare = pool.submit(() -> {
                    start.await();
                    return prepare(operation, "REASSIGN", raceSource, raceTarget).andReturn().getResponse().getStatus() == 200;
                });
                start.countDown();
                boolean written = write.get(15, TimeUnit.SECONDS);
                boolean prepared = prepare.get(15, TimeUnit.SECONDS);
                assertFalse(written && prepared, "Yazma ve hazırlama birlikte başarılı olamaz (tur " + round + ").");
                assertTrue(written || prepared, "İkisi de başarısız olamaz; yazma ya sayıldı ya engellendi (tur " + round + ").");
            }
        }
    }

    @Test
    void twoConcurrentPreparesOnTheSameGameYieldExactlyOnePrepared() throws Exception {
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
                assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM game_identity_operations WHERE state = 'PREPARED'",
                        Integer.class));
            }
        }
    }

    private int prepareStatus(CountDownLatch start, UUID operation, UUID from, UUID to) throws Exception {
        start.await();
        return prepare(operation, "REASSIGN", from, to).andReturn().getResponse().getStatus();
    }

    // ---- Kurtarma ----

    @Test
    void recoveryNeverReleasesTheBlockWithoutAConfirmedMatchingDecision() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        // PENDING / 404 / erişilemez / Auth erişilemez: port boş döner.
        assertEquals(0, resolver.resolveOpenOperations());
        assertTrue(blocked(source) && blocked(target));
        // Gövde uyuşmazlığı, bu servisi içermeyen katılımcı listesi ve başka operasyon kimliği engeli kaldırmaz.
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "SPLIT", source, target,
                List.of("lfp-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(operation, "REASSIGN", source, target,
                List.of("review-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        when(game.decision(operation)).thenReturn(Optional.of(new GameDecision(UUID.randomUUID(), "REASSIGN", source,
                target, List.of("lfp-service"), "ABORTED", 1)));
        assertEquals(0, resolver.resolveOpenOperations());
        assertTrue(blocked(source));
    }

    @Test
    void recoveryAppliesGamesAbortAndCommitDecisions() throws Exception {
        UUID aborted = UUID.randomUUID();
        UUID committed = UUID.randomUUID();
        UUID otherSource = UUID.randomUUID();
        UUID otherTarget = UUID.randomUUID();
        prepare(aborted, "REASSIGN", source, target).andExpect(status().isOk());
        prepare(committed, "SPLIT", otherSource, otherTarget).andExpect(status().isOk());
        when(game.decision(aborted)).thenReturn(Optional.of(new GameDecision(aborted, "REASSIGN", source, target,
                List.of("lfp-service", "event-service"), "ABORTED", 2)));
        when(game.decision(committed)).thenReturn(Optional.of(new GameDecision(committed, "SPLIT", otherSource,
                otherTarget, List.of("lfp-service"), "COMMITTED", 1)));
        assertEquals(2, resolver.resolveOpenOperations());
        assertFalse(blocked(source) || blocked(target) || blocked(otherSource) || blocked(otherTarget));
        read(aborted).andExpect(jsonPath("$.state").value("ABORTED")).andExpect(jsonPath("$.decisionVersion").value(2));
        read(committed).andExpect(jsonPath("$.state").value("COMMITTED"));
        assertEquals(0, resolver.resolveOpenOperations(), "Terminal kayıtlar yeniden sorgulanmaz.");
        finish(aborted, "ABORTED", source, target, 2).andExpect(status().isOk());
    }

    @Test
    void preparedStateSurvivesAParticipantRestartBecauseItIsDurable() throws Exception {
        UUID operation = UUID.randomUUID();
        prepare(operation, "REASSIGN", source, target).andExpect(status().isOk());
        // Süreç yeniden başladığında bellekte hiçbir şey yoktur; engel yalnız tablodan okunur.
        assertTrue(blocked(source));
        createListing(newUser(), listingBody(source)).andExpect(status().isConflict());
        assertEquals(0, resolver.resolveOpenOperations(), "Karar yoksa çözücü hiçbir şeyi kaldırmaz.");
        assertTrue(blocked(source));
    }

    // ---- Yardımcılar ----

    private boolean blocked(UUID gameId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM game_identity_operations WHERE state = 'PREPARED'"
                + " AND (source_game_id = ? OR target_game_id = ?))", Boolean.class, gameId, gameId));
    }

    private ResultActions prepare(UUID operation, String kind, UUID from, UUID to) throws Exception {
        return call(post(BASE + operation + "/prepare"), "game-identity:prepare", body(1, kind, from, to));
    }

    private ResultActions finish(UUID operation, String decision, UUID from, UUID to, int version) throws Exception {
        return call(post(BASE + operation + "/finalize"), "game-identity:finalize",
                finalizeBody("REASSIGN", from, to, decision, version));
    }

    private ResultActions read(UUID operation) throws Exception {
        return call(get(BASE + operation), "game-identity:read", null);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String scope, String json) throws Exception {
        return send(request, claims(scope), json);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, JWTClaimsSet.Builder claims, String json) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(SIGNING_KEY, SERVICE_TOKEN_TYPE, claims.build()));
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mockMvc.perform(request);
    }

    private static String body(Integer contractVersion, String kind, UUID from, UUID to) {
        return "{" + (contractVersion == null ? "" : "\"contractVersion\":" + contractVersion + ",")
                + (kind == null ? "" : "\"kind\":\"" + kind + "\",")
                + (from == null ? "" : "\"sourceGameId\":\"" + from + "\",") + "\"targetGameId\":\"" + to + "\"}";
    }

    private static String finalizeBody(String kind, UUID from, UUID to, String decision, int version) {
        return "{\"contractVersion\":1,\"kind\":\"" + kind + "\",\"sourceGameId\":\"" + from + "\",\"targetGameId\":\""
                + to + "\",\"decision\":\"" + decision + "\",\"decisionVersion\":" + version + "}";
    }

    private static JWTClaimsSet.Builder claims(String scope) {
        Instant now = Instant.now();
        var builder = new JWTClaimsSet.Builder().issuer(ISSUER).audience(SERVICE_AUDIENCE).subject("svc:game-service")
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(30)))
                .jwtID(UUID.randomUUID().toString());
        return scope == null ? builder : builder.claim(GAME_SERVICE_TYPE_SCOPE, scope);
    }
}
