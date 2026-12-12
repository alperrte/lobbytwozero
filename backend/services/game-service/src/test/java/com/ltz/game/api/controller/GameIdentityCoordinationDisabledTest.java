package com.ltz.game.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ltz.game.AuthenticatedApiTest;
import com.ltz.game.application.port.GameIdentityParticipantPort;
import com.ltz.game.application.service.GameIdentityCoordinator;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository.Operation;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * GAME-26 koordinasyon bayrağı KAPALIYKEN (varsayılan) davranış: yeni gerçek taşıma/ayırma alınmaz (eski 409 koruması sürer), ama
 * bayrak kapatılmadan önce başlamış operasyonların toparlanması ve durum/karar okumaları çalışmaya devam eder; böylece bayrağı
 * kapatmak katılımcılardaki engeli sonsuza dek açık bırakmaz.
 */
@Transactional(propagation = Propagation.NEVER)
@TestPropertySource(properties = {"ltz.game.identity.coordination.worker=false", "ltz.game.identity.coordination.stale-after=PT0S",
    "ltz.game.identity.coordination.max-backoff=PT0S"})
class GameIdentityCoordinationDisabledTest extends AuthenticatedApiTest {
    private static final List<String> PARTICIPANTS = List.of("community-service", "content-service", "event-service", "lfp-service", "library-service", "performance-service", "review-service");

    /** Her çağrıyı kaydeden ve onaylayan katılımcı sahtesi. */
    public static class RecordingParticipants implements GameIdentityParticipantPort {
        final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public PrepareOutcome prepare(String participant, Body body) {
            calls.add("prepare:" + participant);
            return PrepareOutcome.prepared();
        }

        @Override
        public boolean finalizeDecision(String participant, Body body, String decision, int decisionVersion) {
            calls.add("finalize:" + participant + ":" + decision);
            return true;
        }
    }

    @TestConfiguration
    public static class Participants {
        @Bean @Primary RecordingParticipants recordingParticipants() { return new RecordingParticipants(); }
    }

    @Autowired RecordingParticipants fake;
    @Autowired GameIdentityCoordinator coordinator;
    @Autowired GameIdentityOperationRepository operations;

    @AfterEach void cleanup() {
        jdbc.execute("truncate game_identity_audits, game_identity_operation_participants, game_identity_operations, game_admin_audits");
        jdbc.update("delete from game_external_refs");
        jdbc.update("delete from games");
    }

    private UUID openOperationLeftByAnEarlierProcess(UUID source, UUID target) {
        UUID operation = UUID.randomUUID();
        operations.insert(new Operation(operation, "left-open-" + operation, "0".repeat(64), "REASSIGN", "STEAM", "20345", source, target,
                ADMIN_ID, "Doğrulanmış mağaza kimliği kanıtı", "PREPARING", null, null, 0, null, null));
        operations.insertParticipants(operation, PARTICIPANTS);
        return operation;
    }

    @Test void newOperationsAreRefusedButRecoveryDeliveryAndReadsStillWork() throws Exception {
        assertFalse(coordinator.enabled(), "Bayrak varsayılan olarak kapalıdır.");
        UUID source = game("Source", "EXTERNAL", "MAIN_GAME", "ACTIVE");
        UUID target = game("Target", "INTERNAL", "MAIN_GAME", "ACTIVE");
        jdbc.update("insert into game_external_refs(id,game_id,provider,external_id) values (?,?,'STEAM','20345')", UUID.randomUUID(), source);
        UUID operation = openOperationLeftByAnEarlierProcess(source, target);
        assertTrue(operations.isBlocked(source), "Açık operasyon yerel yazıcıları engeller.");

        // Yeni gerçek taşıma alınmaz: eski güvenli yol (409) sürer, koordinasyon kaydı oluşmaz.
        send(post("/api/v1/game/admin/identity/reassign").header("Idempotency-Key", "key-" + UUID.randomUUID()), admin(),
                "{\"provider\":\"STEAM\",\"externalId\":\"20345\",\"expectedGameId\":\"" + source + "\",\"targetGameId\":\"" + target
                        + "\",\"evidence\":\"Doğrulanmış mağaza kimliği kanıtı\"}")
                .andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("select count(*) from game_identity_operations", Integer.class));

        // Önceden başlamış operasyon yine de toparlanır ve karar teslim edilir.
        assertEquals(1, coordinator.abortStale());
        assertEquals("ABORTED", jdbc.queryForObject("select state from game_identity_operations where operation_id=?", String.class, operation));
        assertEquals(1, coordinator.redeliver());
        assertEquals(PARTICIPANTS.stream().map(name -> "finalize:" + name + ":ABORTED").sorted().toList(),
                fake.calls.stream().sorted().toList());
        assertFalse(operations.isBlocked(source), "Karar verilip teslim edilince engel kalkar.");

        // Durum ve karar uçları bayraktan bağımsız okunur.
        send(get("/api/v1/game/admin/identity/operations/" + operation), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
        send(get("/internal/v1/game-identity/operations/" + operation + "/decision"),
                serviceToken("svc:library-service", "game-identity:decision:read"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED"));
    }

    private static String serviceToken(String subject, String scope) throws Exception {
        Instant now = Instant.now();
        return AccountErasureTest.serviceToken(new JWTClaimsSet.Builder().issuer("ltz-auth").audience("game-service").subject(subject)
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(30)))
                .jwtID(UUID.randomUUID().toString()).claim("scope", scope));
    }
}
