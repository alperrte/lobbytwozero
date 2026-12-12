package com.ltz.game.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ltz.game.AuthenticatedApiTest;
import com.ltz.game.application.port.Actor;
import com.ltz.game.application.port.GameIdentityParticipantPort;
import com.ltz.game.application.service.DeveloperGrantService;
import com.ltz.game.application.service.GameIdentityCoordinator;
import com.ltz.game.application.service.GameIdentityLocalGuard;
import com.ltz.game.domain.enums.ActorRole;
import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * GAME-26 koordinatörü gerçek PostgreSQL, gerçek güvenlik zinciri ve gerçek yerel yazma engeliyle; yalnız katılımcı HTTP
 * çağrıları betiklenebilir bir sahte ile değiştirilmiştir (gerçek katılımcı davranışı ayrı servis testlerinde ve istemci testinde
 * sınanır). Testler işlem dışı çalışır (karar/kilit/commit davranışı gerçek commit gerektirir) ve verisini kendisi temizler.
 */
@Transactional(propagation = Propagation.NEVER)
@TestPropertySource(properties = {"ltz.game.identity.coordination.enabled=true", "ltz.game.identity.coordination.worker=false",
    "ltz.game.identity.coordination.stale-after=PT0S", "ltz.game.identity.coordination.max-backoff=PT0S"})
class GameIdentityCoordinationTest extends AuthenticatedApiTest {
    private static final String ROOT = "/api/v1/game/admin/identity/";
    private static final String EVIDENCE = "Doğrulanmış mağaza kimliği kanıtı";
    private static final List<String> PARTICIPANTS = List.of("community-service", "content-service", "event-service", "lfp-service", "library-service", "performance-service", "review-service");

    /** Katılımcı çağrılarının betiklenebilir sahtesi; çağrı sırası {@link #calls} içinde tutulur. */
    public static class FakeParticipants implements GameIdentityParticipantPort {
        final List<String> calls = new CopyOnWriteArrayList<>();
        final Map<String, PrepareOutcome> prepareResults = new ConcurrentHashMap<>();
        final Set<String> unacknowledged = ConcurrentHashMap.newKeySet();
        volatile Consumer<String> beforePrepare = name -> { };

        void reset() {
            calls.clear();
            prepareResults.clear();
            unacknowledged.clear();
            beforePrepare = name -> { };
        }

        @Override
        public PrepareOutcome prepare(String participant, Body body) {
            calls.add("prepare:" + participant);
            beforePrepare.accept(participant);
            return prepareResults.getOrDefault(participant, PrepareOutcome.prepared());
        }

        @Override
        public boolean finalizeDecision(String participant, Body body, String decision, int decisionVersion) {
            calls.add("finalize:" + participant + ":" + decision);
            return !unacknowledged.contains(participant);
        }

        long count(String prefix) {
            return calls.stream().filter(call -> call.startsWith(prefix)).count();
        }
    }

    @TestConfiguration
    public static class Participants {
        @Bean @Primary FakeParticipants fakeParticipants() { return new FakeParticipants(); }
    }

    @Autowired FakeParticipants fake;
    @Autowired GameIdentityCoordinator coordinator;
    @Autowired GameIdentityOperationRepository operations;
    @Autowired DeveloperGrantService grants;
    @Autowired GameIdentityLocalGuard localGuard;
    @Autowired TransactionTemplate transaction;

    @BeforeEach void resetFake() { fake.reset(); }

    @AfterEach void cleanup() {
        jdbc.execute("truncate game_identity_audits, game_identity_operation_participants, game_identity_operations, game_admin_audits");
        jdbc.update("delete from game_developer_grants");
        jdbc.update("delete from game_external_refs");
        jdbc.update("delete from games");
    }

    // ---- yardımcılar ----

    private UUID sourceGame(String appId) {
        UUID id = game("Source title " + appId, "EXTERNAL", "MAIN_GAME", "ACTIVE");
        jdbc.update("insert into game_external_refs(id,game_id,provider,external_id) values (?,?,'STEAM',?)", UUID.randomUUID(), id, appId);
        return id;
    }

    private UUID targetGame() { return game("Target title", "INTERNAL", "MAIN_GAME", "ACTIVE"); }

    private static String reassignBody(String appId, UUID expected, UUID target) {
        return "{\"provider\":\"STEAM\",\"externalId\":\"" + appId + "\",\"expectedGameId\":\"" + expected + "\",\"targetGameId\":\""
                + target + "\",\"evidence\":\"" + EVIDENCE + "\"}";
    }

    private static String splitBody(String appId, UUID expected) {
        return "{\"provider\":\"STEAM\",\"externalId\":\"" + appId + "\",\"expectedGameId\":\"" + expected + "\",\"evidence\":\""
                + EVIDENCE + "\"}";
    }

    private ResultActions reassign(String key, String appId, UUID expected, UUID target) throws Exception {
        return send(post(ROOT + "reassign").header("Idempotency-Key", key), admin(), reassignBody(appId, expected, target));
    }

    private ResultActions split(String key, String appId, UUID expected) throws Exception {
        return send(post(ROOT + "split").header("Idempotency-Key", key), admin(), splitBody(appId, expected));
    }

    private static String key() { return "key-" + UUID.randomUUID(); }

    /** Süreç ölümünü simüle eder: Error, koordinatörün RuntimeException yakalamasından geçer ve operasyon kararsız kalır. */
    private static final class SimulatedCrash extends Error {
        private static final long serialVersionUID = 1L;
        SimulatedCrash() { super("simüle edilen koordinatör çökmesi", null, false, false); }
    }

    /** İstek ya yanıtsız kesilir (Error dışarı sızar) ya da DispatcherServlet onu 500 yapar; her iki halde karar verilmemiş olmalıdır. */
    private static void crash(org.junit.jupiter.api.function.ThrowingSupplier<ResultActions> request) throws Exception {
        ResultActions result;
        try {
            result = request.get();
        } catch (Throwable _) {
            return;
        }
        result.andExpect(status().isInternalServerError());
    }

    private long count(String table) { return jdbc.queryForObject("select count(*) from " + table, Long.class); }

    private UUID mappedGame(String appId) {
        return jdbc.queryForObject("select game_id from game_external_refs where external_id=?", UUID.class, appId);
    }

    private String state(UUID operationId) {
        return jdbc.queryForObject("select state from game_identity_operations where operation_id=?", String.class, operationId);
    }

    private UUID onlyOperation() {
        return jdbc.queryForObject("select operation_id from game_identity_operations", UUID.class);
    }

    private List<String> finalizeCalls(String decision) {
        return fake.calls.stream().filter(call -> call.endsWith(":" + decision) && call.startsWith("finalize:"))
                .map(call -> call.split(":")[1]).sorted().toList();
    }

    // ---- başarılı yollar ----

    @Test void committedReassignMovesTheMappingOnceAuditsAndDeliversToEveryParticipant() throws Exception {
        UUID source = sourceGame("12345");
        UUID target = targetGame();
        jdbc.update("insert into game_localized_descriptions(id,game_id,language,description,source,fetched_at) values (?,?,'tr','önbellek','STEAM',now())",
                UUID.randomUUID(), source);
        String key = key();
        String response = reassign(key, "12345", source, target).andExpect(status().isOk())
                .andExpect(jsonPath("$.gameId").value(target.toString())).andExpect(jsonPath("$.state").value("COMMITTED"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(response.contains("operationId"));
        assertEquals(target, mappedGame("12345"));
        assertEquals(1, count("game_identity_audits"));
        assertEquals("MAP", jdbc.queryForObject("select action from game_identity_audits", String.class));
        assertEquals(0, count("game_localized_descriptions"), "Türetilmiş önbellek atılır.");
        UUID operation = onlyOperation();
        assertEquals("COMMITTED", state(operation));
        assertEquals(1, jdbc.queryForObject("select decision_version from game_identity_operations", Integer.class));
        assertEquals(PARTICIPANTS.size(), jdbc.queryForObject(
                "select count(*) from game_identity_operation_participants where prepare_state='PREPARED' and finalize_state='ACKED'", Integer.class));
        assertEquals(PARTICIPANTS, finalizeCalls("COMMITTED"));
        assertEquals(PARTICIPANTS.size(), fake.count("prepare:"));
        // Operasyon sonrası kalıcı engel kalmaz.
        assertFalse(operations.isBlocked(source) || operations.isBlocked(target));
    }

    @Test void eachOfTheSixParticipantsCanRejectAndTheOperationAbortsWithoutMutation() throws Exception {
        int index = 0;
        for (String rejecting : PARTICIPANTS) {
            String appId = "9" + index++ + "0001";
            UUID source = sourceGame(appId);
            UUID target = targetGame();
            fake.reset();
            fake.prepareResults.put(rejecting, GameIdentityParticipantPort.PrepareOutcome.rejected("GAME_REFERENCES_EXIST"));
            reassign(key(), appId, source, target).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
            assertEquals(source, mappedGame(appId), rejecting);
            assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"), rejecting);
            assertFalse(operations.isBlocked(source) || operations.isBlocked(target), rejecting);
        }
        assertEquals(PARTICIPANTS.size(), jdbc.queryForObject("select count(*) from game_identity_operations where state='ABORTED'", Integer.class));
        assertEquals(0, count("game_identity_audits"));
    }

    /** Yedi katılımcıya geçişten önce başlamış 4 katılımcılı operasyon, kendi dondurulmuş kümesiyle kurtarılır; Event/LFP/Performance'a çağrı gitmez. */
    @Test void operationStartedWithTheLegacyFourParticipantSetIsRecoveredWithItsOwnPersistedSet() throws Exception {
        UUID source = sourceGame("97001");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("content-service".equals(name)) {
                throw new SimulatedCrash();
            }
        };
        crash(() -> reassign(key(), "97001", source, target));
        UUID operation = onlyOperation();
        assertEquals("PREPARING", state(operation));
        jdbc.update("delete from game_identity_operation_participants where operation_id=? and participant in ('event-service','lfp-service','performance-service')", operation);
        assertEquals(4, jdbc.queryForObject("select count(*) from game_identity_operation_participants where operation_id=?", Integer.class, operation));
        fake.reset();
        assertEquals(1, coordinator.abortStale());
        assertEquals("ABORTED", state(operation));
        assertEquals(1, coordinator.redeliver());
        assertEquals(List.of("community-service", "content-service", "library-service", "review-service"), finalizeCalls("ABORTED"));
        assertFalse(operations.isBlocked(source) || operations.isBlocked(target));
        assertEquals(source, mappedGame("97001"));
    }

    @Test void sameKeyAndBodyReplaysTheStoredResultWithoutNewCallsOrAudits() throws Exception {
        UUID source = sourceGame("12346");
        UUID target = targetGame();
        String key = key();
        reassign(key, "12346", source, target).andExpect(status().isOk());
        int calls = fake.calls.size();
        reassign(key, "12346", source, target).andExpect(status().isOk()).andExpect(jsonPath("$.operationId").value(onlyOperation().toString()))
                .andExpect(jsonPath("$.state").value("COMMITTED"));
        assertEquals(calls, fake.calls.size());
        assertEquals(1, count("game_identity_audits"));
        // Aynı anahtar, farklı gövde: reddedilir ve hiçbir şey değişmez.
        send(post(ROOT + "reassign").header("Idempotency-Key", key), admin(), reassignBody("12346", source, UUID.randomUUID()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_IDEMPOTENCY_CONFLICT"));
        assertEquals(1, count("game_identity_operations"));
    }

    @Test void splitCreatesExactlyOneGameWithThePreAllocatedIdEvenWhenTheCallIsRepeated() throws Exception {
        UUID source = sourceGame("22345");
        long games = count("games");
        String key = key();
        String created = read(split(key, "22345", source).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("COMMITTED")),
                "$.gameId");
        UUID separated = UUID.fromString(created);
        assertEquals(separated, mappedGame("22345"));
        assertEquals(games + 1, count("games"));
        assertEquals("SPLIT", jdbc.queryForObject("select action from game_identity_audits", String.class));
        assertEquals(separated, jdbc.queryForObject("select target_game_id from game_identity_operations", UUID.class));
        // Yanıtı kaybolan istemci aynı anahtarla tekrarlar: ikinci oyun ya da ikinci audit oluşmaz.
        split(key, "22345", source).andExpect(status().isOk()).andExpect(jsonPath("$.gameId").value(created));
        assertEquals(games + 1, count("games"));
        assertEquals(1, count("game_identity_audits"));
    }

    @Test void strictNoOpReassignKeepsTheSafePathAndNeedsNoKeyOrOperation() throws Exception {
        UUID source = sourceGame("32345");
        send(post(ROOT + "reassign"), admin(), reassignBody("32345", source, source)).andExpect(status().isOk())
                .andExpect(jsonPath("$.gameId").value(source.toString()));
        assertEquals(0, count("game_identity_operations"));
        assertEquals(0, fake.calls.size());
    }

    // ---- reddetme / iptal ----

    @Test void participantReferenceRejectionAbortsAndEveryParticipantReceivesAbortedIncludingUnreachedOnes() throws Exception {
        UUID source = sourceGame("42345");
        UUID target = targetGame();
        fake.prepareResults.put("content-service", GameIdentityParticipantPort.PrepareOutcome.rejected("GAME_REFERENCES_EXIST"));
        reassign(key(), "42345", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST")).andExpect(jsonPath("$.operationId").exists());
        assertEquals(source, mappedGame("42345"));
        assertEquals(0, count("game_identity_audits"));
        UUID operation = onlyOperation();
        assertEquals("ABORTED", state(operation));
        assertEquals("GAME_REFERENCES_EXIST", jdbc.queryForObject("select abort_reason from game_identity_operations", String.class));
        // Prepare content'te durdu (community prepared, content rejected); library/review hiç hazırlanmadı: yine de hepsine ABORTED gider.
        assertEquals(2, fake.count("prepare:"));
        assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"));
        assertFalse(operations.isBlocked(source));
        assertFalse(operations.isBlocked(target));
    }

    @Test void unreachableParticipantAbortsWithServiceUnavailableAndTheDecisionIsFinal() throws Exception {
        UUID source = sourceGame("52345");
        UUID target = targetGame();
        fake.prepareResults.put("community-service", GameIdentityParticipantPort.PrepareOutcome.failed("PARTICIPANT_UNAVAILABLE"));
        String key = key();
        reassign(key, "52345", source, target).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_COORDINATION_UNAVAILABLE"));
        assertEquals("ABORTED", state(onlyOperation()));
        assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"));
        assertEquals(source, mappedGame("52345"));
        // Aynı anahtarla tekrar, kalıcı kararı değiştirmez ve yeniden prepare etmez.
        fake.reset();
        reassign(key, "52345", source, target).andExpect(status().isServiceUnavailable());
        assertEquals(0, fake.count("prepare:"));
        // Yeni anahtarla yeni bir deneme mümkündür.
        reassign(key(), "52345", source, target).andExpect(status().isOk());
        assertEquals(target, mappedGame("52345"));
    }

    @Test void otherRejectionCodesBecomeParticipantRejected() throws Exception {
        UUID source = sourceGame("62345");
        fake.prepareResults.put("review-service", GameIdentityParticipantPort.PrepareOutcome.rejected("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        reassign(key(), "62345", source, targetGame()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_PARTICIPANT_REJECTED"));
        assertEquals("ABORTED", state(onlyOperation()));
    }

    @Test void localReferenceBlocksBeforeAnyParticipantIsCalled() throws Exception {
        UUID source = sourceGame("72345");
        UUID target = targetGame();
        grants.grant(Actor.of(ADMIN_ID, Set.of(ActorRole.ADMIN)), source, DEVELOPER_ID, "Geliştirici yetkisi gerekçesi");
        reassign(key(), "72345", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_REFERENCES_EXIST"));
        assertEquals(0, count("game_identity_operations"));
        assertEquals(0, fake.calls.size());
        assertEquals(source, mappedGame("72345"));
    }

    @Test void mappingChangedBetweenPrepareAndCommitAbortsWithoutMutation() throws Exception {
        UUID source = sourceGame("82345");
        UUID target = targetGame();
        UUID elsewhere = targetGame();
        fake.beforePrepare = name -> {
            if ("library-service".equals(name)) {
                jdbc.update("update game_external_refs set game_id=? where external_id='82345'", elsewhere);
            }
        };
        reassign(key(), "82345", source, target).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_MAPPING_CONFLICT"));
        assertEquals(elsewhere, mappedGame("82345"));
        assertEquals("ABORTED", state(onlyOperation()));
        assertEquals("MAPPING_CHANGED", jdbc.queryForObject("select abort_reason from game_identity_operations", String.class));
        assertEquals(0, count("game_identity_audits"));
        assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"));
    }

    @Test void overlappingOperationOnTheSameGameIsRejectedWhileTheFirstIsOpen() throws Exception {
        UUID source = sourceGame("92345");
        UUID target = targetGame();
        UUID other = sourceGame("92346");
        int[] statuses = new int[1];
        // İç içe çağrı (aynı hedef oyun) hedefi açık olan operasyonla çakışır; dış çağrı yine de tamamlanır.
        fake.beforePrepare = name -> {
            if ("community-service".equals(name)) {
                var nested = new GameIdentityCoordinator.Command("REASSIGN", "STEAM", "92346", other, target, EVIDENCE, key(), ADMIN_ID);
                var error = assertThrows(GameIdentityCoordinationException.class, () -> coordinator.execute(nested));
                statuses[0] = error.status();
                assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
            }
        };
        reassign(key(), "92345", source, target).andExpect(status().isOk());
        assertEquals(409, statuses[0]);
        assertEquals(1, count("game_identity_operations"));
        assertEquals(other, mappedGame("92346"));
    }

    // ---- kalıcı teslim, kurtarma ve çit ----

    @Test void lostAcknowledgementKeepsTheCommitAndIsRetriedOnlyForThePendingParticipant() throws Exception {
        UUID source = sourceGame("13345");
        UUID target = targetGame();
        fake.unacknowledged.add("review-service");
        reassign(key(), "13345", source, target).andExpect(status().isOk());
        assertEquals(target, mappedGame("13345"));
        assertEquals("PENDING", jdbc.queryForObject(
                "select finalize_state from game_identity_operation_participants where participant='review-service'", String.class));
        assertEquals(1, jdbc.queryForObject(
                "select finalize_attempts from game_identity_operation_participants where participant='review-service'", Integer.class));
        fake.calls.clear();
        fake.unacknowledged.clear();
        assertEquals(1, coordinator.redeliver());
        assertEquals(List.of("finalize:review-service:COMMITTED"), fake.calls);
        assertEquals("ACKED", jdbc.queryForObject(
                "select finalize_state from game_identity_operation_participants where participant='review-service'", String.class));
        assertEquals(0, coordinator.redeliver(), "Teslim tamamlanınca iş kalmaz.");
        assertEquals(target, mappedGame("13345"), "ACK eksikliği yerel mutasyonu geri almaz.");
    }

    @Test void coordinatorCrashLeavesTheBlockAndRecoveryAbortsAndDeliversWithoutGuessing() throws Exception {
        UUID source = sourceGame("23345");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("content-service".equals(name)) {
                throw new SimulatedCrash();
            }
        };
        crash(() -> reassign(key(), "23345", source, target));
        UUID operation = onlyOperation();
        assertEquals("PREPARING", state(operation));
        assertTrue(operations.isBlocked(source) && operations.isBlocked(target), "Karar yokken engel kalıcıdır.");
        assertEquals(source, mappedGame("23345"));
        // Karar sorgusu: PENDING.
        fake.reset();
        assertEquals(1, coordinator.abortStale());
        assertEquals("ABORTED", state(operation));
        assertEquals("COORDINATOR_TIMEOUT", jdbc.queryForObject("select abort_reason from game_identity_operations", String.class));
        assertEquals(1, coordinator.redeliver());
        assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"));
        assertFalse(operations.isBlocked(source));
        assertEquals(0, coordinator.abortStale(), "Karar bir kez verilir; yeniden iptal edilmez.");
    }

    @Test void staleWorkerFenceCannotRecordDeliveryResults() throws Exception {
        UUID source = sourceGame("33345");
        UUID target = targetGame();
        fake.unacknowledged.add("library-service");
        reassign(key(), "33345", source, target).andExpect(status().isOk());
        UUID operation = onlyOperation();
        long first = operations.claim(operation, "worker-a", Duration.ofSeconds(60)).orElseThrow();
        assertTrue(operations.claim(operation, "worker-b", Duration.ofSeconds(60)).isEmpty(), "Kiralama alınmışken ikinci işçi giremez.");
        jdbc.update("update game_identity_operations set lease_until = now() - interval '1 second' where operation_id = ?", operation);
        long second = operations.claim(operation, "worker-b", Duration.ofSeconds(60)).orElseThrow();
        assertTrue(second > first);
        assertFalse(operations.markDelivered(operation, "library-service", first), "Eski çit teslim sonucu yazamaz.");
        assertFalse(operations.markDeliveryFailed(operation, "library-service", first, "X", Duration.ofSeconds(1)));
        assertTrue(operations.markDelivered(operation, "library-service", second));
        operations.release(operation, second);
    }

    @Test void concurrentRequestsWithTheSameKeyProduceOneOperationAndOneMutation() throws Exception {
        UUID source = sourceGame("43345");
        UUID target = targetGame();
        String key = key();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var tasks = List.of(pool.submit(() -> {
                start.await();
                return reassign(key, "43345", source, target).andReturn().getResponse().getStatus();
            }), pool.submit(() -> {
                start.await();
                return reassign(key, "43345", source, target).andReturn().getResponse().getStatus();
            }));
            start.countDown();
            for (var task : tasks) {
                int code = task.get(30, TimeUnit.SECONDS);
                assertTrue(code == 200 || code == 409, "Beklenmeyen durum: " + code);
            }
        }
        assertEquals(1, count("game_identity_operations"));
        assertEquals(1, count("game_identity_audits"));
        assertEquals(target, mappedGame("43345"));
        assertEquals(PARTICIPANTS.size(), fake.count("prepare:"));
    }

    // ---- yerel yazma engeli ----

    @Test void localWritersAreRefusedWhileAnOperationIsOpenAndFreeAfterTheDecision() throws Exception {
        UUID source = sourceGame("53345");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("content-service".equals(name)) {
                throw new SimulatedCrash();
            }
        };
        crash(() -> reassign(key(), "53345", source, target));
        Actor admin = Actor.of(ADMIN_ID, Set.of(ActorRole.ADMIN));
        for (UUID blocked : List.of(source, target)) {
            var error = assertThrows(GameIdentityCoordinationException.class,
                    () -> grants.grant(admin, blocked, DEVELOPER_ID, "Geliştirici yetkisi gerekçesi"));
            assertEquals(409, error.status());
            assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", error.code());
        }
        assertEquals(0, count("game_developer_grants"));
        send(post("/api/v1/game/feedback"), token(UUID.randomUUID(), "PLAYER"),
                "{\"gameId\":\"" + source + "\",\"type\":\"GENERAL\",\"title\":\"Başlık\",\"body\":\"Geri bildirim metni\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        assertEquals(0, count("game_developer_feedback"));
        // Yetki, yazma engelinden önce denetlenir: yetkisiz geliştirici operasyon durumunu 409 ile öğrenemez (403).
        send(post("/api/v1/game/developer/games/" + target + "/update-notes"), developer(), "{\"title\":\"Not\",\"body\":\"Metin\"}")
                .andExpect(status().isForbidden());
        send(post("/api/v1/game/developer/games/" + target + "/media"), developer(),
                "{\"type\":\"IMAGE\",\"url\":\"https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1/a.jpg\"}")
                .andExpect(status().isForbidden());
        send(put("/api/v1/game/developer/games/" + target + "/description"), developer(), "{\"description\":\"Açıklama\"}")
                .andExpect(status().isForbidden());
        // Yetkili geliştirici için engel 409 olarak sürer.
        jdbc.update("insert into game_developer_grants(id,game_id,developer_user_id,granted_by,granted_at) values (?,?,?,?,now())",
                UUID.randomUUID(), target, DEVELOPER_ID, ADMIN_ID);
        send(post("/api/v1/game/developer/games/" + target + "/update-notes"), developer(), "{\"title\":\"Not\",\"body\":\"Metin\"}")
                .andExpect(status().isConflict());
        send(post("/api/v1/game/developer/games/" + target + "/media"), developer(),
                "{\"type\":\"IMAGE\",\"url\":\"https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1/a.jpg\"}")
                .andExpect(status().isConflict());
        send(put("/api/v1/game/developer/games/" + target + "/description"), developer(), "{\"description\":\"Açıklama\"}")
                .andExpect(status().isConflict());
        jdbc.update("delete from game_developer_grants where game_id = ?", target);
        // İlgisiz oyun serbest.
        UUID unrelated = targetGame();
        grants.grant(admin, unrelated, DEVELOPER_ID, "Geliştirici yetkisi gerekçesi");
        coordinator.abortStale();
        grants.grant(admin, source, DEVELOPER_ID, "Geliştirici yetkisi gerekçesi");
        assertEquals(2, count("game_developer_grants"));
    }

    @Test void feedbackAndModuleWritersAreGuardedByTheSameBlock() throws Exception {
        UUID source = sourceGame("63345");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("review-service".equals(name)) {
                throw new SimulatedCrash();
            }
        };
        crash(() -> reassign(key(), "63345", source, target));
        send(put("/api/v1/game/admin/games/" + target + "/achievements/ach-one"), admin(),
                "{\"title\":\"Başarım\",\"description\":\"Açıklama\",\"visible\":true,\"reason\":\"Doğrulanmış başarım tanımı\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_IN_PROGRESS"));
        assertEquals(0, count("game_achievement_definitions"));
        assertEquals(0, count("game_developer_contents") + count("game_developer_media") + count("game_update_notes"));
    }

    @Test void guardLimitsOnlyTheAdvisoryLockAndLeavesLaterRowLocksUnbounded() {
        UUID game = targetGame();
        String before = transactionResult(() -> jdbc.queryForObject("select current_setting('lock_timeout')", String.class));
        String inside = transactionResult(() -> {
            operations.lockGameSharedBounded(game);
            return jdbc.queryForObject("select current_setting('lock_timeout')", String.class);
        });
        assertEquals(before, inside);
    }

    @Test void guardMapsAnAdvisoryLockTimeoutToServiceUnavailableNotToAnInternalError() throws Exception {
        UUID game = targetGame();
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService holder = Executors.newSingleThreadExecutor()) {
            try {
                holder.submit(() -> transaction.executeWithoutResult(_ -> {
                    operations.lockGameExclusive(game);
                    held.countDown();
                    await(release);
                }));
                assertTrue(held.await(10, TimeUnit.SECONDS));
                var error = assertThrows(GameIdentityCoordinationException.class,
                        () -> transaction.executeWithoutResult(_ -> localGuard.requireWritable(game)));
                assertEquals(503, error.status());
                assertEquals("GAME_IDENTITY_COORDINATION_UNAVAILABLE", error.code());
            } finally {
                release.countDown();
            }
        }
    }

    @Test void reassignReturnsServiceUnavailableWhenAnotherTransactionHoldsTheGameLockAndLeavesNoOperation() throws Exception {
        UUID source = sourceGame("83345");
        UUID target = targetGame();
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (ExecutorService holder = Executors.newSingleThreadExecutor()) {
            try {
                holder.submit(() -> transaction.executeWithoutResult(_ -> {
                    operations.lockGameExclusive(source);
                    held.countDown();
                    await(release);
                }));
                assertTrue(held.await(10, TimeUnit.SECONDS));
                reassign(key(), "83345", source, target).andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("GAME_IDENTITY_COORDINATION_UNAVAILABLE"));
            } finally {
                release.countDown();
            }
        }
        assertEquals(0, count("game_identity_operations"));
        assertEquals(0, fake.count("prepare:"));
    }

    private <T> T transactionResult(Supplier<T> work) {
        return transaction.execute(_ -> work.get());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- karar sorgusu (katılımcı kurtarması) ----

    @Test void decisionEndpointReportsPendingThenTheDurableDecisionOnlyToRegisteredParticipants() throws Exception {
        UUID source = sourceGame("73345");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("content-service".equals(name)) {
                throw new SimulatedCrash();
            }
        };
        crash(() -> reassign(key(), "73345", source, target));
        UUID operation = onlyOperation();
        String path = "/internal/v1/game-identity/operations/" + operation + "/decision";
        send(get(path), serviceToken("svc:library-service", "game-identity:decision:read"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.contractVersion").value(1)).andExpect(jsonPath("$.operationId").value(operation.toString()))
                .andExpect(jsonPath("$.state").value("PENDING")).andExpect(jsonPath("$.kind").value("REASSIGN"))
                .andExpect(jsonPath("$.sourceGameId").value(source.toString())).andExpect(jsonPath("$.targetGameId").value(target.toString()))
                .andExpect(jsonPath("$.participants.length()").value(7)).andExpect(jsonPath("$.decisionVersion").doesNotExist());
        coordinator.abortStale();
        send(get(path), serviceToken("svc:content-service", "game-identity:decision:read"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ABORTED")).andExpect(jsonPath("$.decisionVersion").value(1));
        // Yetkisiz çağıranlar.
        send(get(path), serviceToken("svc:social-service", "game-identity:decision:read"), null).andExpect(status().isForbidden());
        send(get(path), serviceToken("svc:library-service", "game-identity:read"), null).andExpect(status().isForbidden());
        send(get(path), serviceToken("svc:library-service", "game-references:read"), null).andExpect(status().isForbidden());
        send(get(path), admin(), null).andExpect(status().isUnauthorized());
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        send(get("/internal/v1/game-identity/operations/" + UUID.randomUUID() + "/decision"),
                serviceToken("svc:library-service", "game-identity:decision:read"), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
    }

    @Test void committedDecisionIsReportedAsCommitted() throws Exception {
        UUID source = sourceGame("83345");
        reassign(key(), "83345", source, targetGame()).andExpect(status().isOk());
        send(get("/internal/v1/game-identity/operations/" + onlyOperation() + "/decision"),
                serviceToken("svc:review-service", "game-identity:decision:read"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED")).andExpect(jsonPath("$.decisionVersion").value(1));
    }

    // ---- yönetici arayüzü ----

    @Test void adminStatusShowsParticipantProgressAndRequiresAdmin() throws Exception {
        UUID source = sourceGame("93345");
        fake.unacknowledged.add("library-service");
        reassign(key(), "93345", source, targetGame()).andExpect(status().isOk());
        UUID operation = onlyOperation();
        send(get(ROOT + "operations/" + operation), admin(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMMITTED")).andExpect(jsonPath("$.participants.length()").value(7))
                .andExpect(jsonPath("$.participants[?(@.participant=='library-service')].finalizeState").value("PENDING"))
                .andExpect(jsonPath("$.evidence").doesNotExist());
        send(get(ROOT + "operations/" + operation), developer(), null).andExpect(status().isForbidden());
        mvc.perform(get(ROOT + "operations/" + operation)).andExpect(status().isUnauthorized());
        send(get(ROOT + "operations/" + UUID.randomUUID()), admin(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_OPERATION_NOT_FOUND"));
    }

    @Test void keyIsRequiredAndMalformedKeysAreRejectedBeforeAnyWork() throws Exception {
        UUID source = sourceGame("104345");
        UUID target = targetGame();
        send(post(ROOT + "reassign"), admin(), reassignBody("104345", source, target)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_GAME_IDENTITY_OPERATION"));
        for (String bad : List.of("short", "has space in it", "x".repeat(129), "emoji-🎮-key-1")) {
            send(post(ROOT + "split").header("Idempotency-Key", bad), admin(), splitBody("104345", source))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, count("game_identity_operations"));
        assertEquals(0, fake.calls.size());
    }

    @Test void nonAdminsCannotStartOperations() throws Exception {
        UUID source = sourceGame("14345");
        UUID target = targetGame();
        for (String user : List.of(developer(), moderator(), token(UUID.randomUUID(), "PLAYER"))) {
            send(post(ROOT + "reassign").header("Idempotency-Key", key()), user, reassignBody("14345", source, target))
                    .andExpect(status().isForbidden());
        }
        send(post(ROOT + "reassign").header("Idempotency-Key", key()), null, reassignBody("14345", source, target))
                .andExpect(status().isUnauthorized());
        assertEquals(0, count("game_identity_operations"));
    }

    // ---- denetim sertleştirmeleri (GAME-26 final audit) ----

    @Test void commitDiscardsDerivedRatingProjectionAndRebuildsDlcParentLinksOfBothGames() throws Exception {
        UUID source = sourceGame("19345");
        UUID target = targetGame();
        UUID unrelated = game("Unrelated", "EXTERNAL", "MAIN_GAME", "ACTIVE");
        UUID dlcOfSource = game("DLC of source", "EXTERNAL", "DLC", "ACTIVE");
        UUID dlcOfUnrelated = game("DLC of unrelated", "EXTERNAL", "DLC", "ACTIVE");
        jdbc.update("update games set parent_game_id=? where id=?", source, dlcOfSource);
        jdbc.update("update games set parent_game_id=? where id=?", unrelated, dlcOfUnrelated);
        for (UUID dlc : List.of(dlcOfSource, dlcOfUnrelated)) {
            jdbc.update("insert into game_metadata_provenance(game_id,field,source,data_state,recorded_at) values (?,'DLC_PARENT','IGDB','AVAILABLE',now())", dlc);
        }
        for (UUID game : List.of(source, target, unrelated)) {
            jdbc.update("insert into game_rating_projection(game_id,average_rating,rating_count,last_seen_scan,synced_at) values (?,7.5,2,1,now())", game);
        }

        reassign(key(), "19345", source, target).andExpect(status().isOk());

        assertEquals(0, jdbc.queryForObject("select count(*) from game_rating_projection where game_id in (?,?)", Integer.class, source, target),
                "Review puan projeksiyonu eski eşleme için atılır (satır yoksa oyun puansızdır).");
        assertEquals(1, jdbc.queryForObject("select count(*) from game_rating_projection where game_id=?", Integer.class, unrelated),
                "İlgisiz oyunun projeksiyonu korunur.");
        assertEquals(null, jdbc.queryForObject("select parent_game_id from games where id=?", UUID.class, dlcOfSource),
                "Taşınan ana oyunun DLC bağlantısı yeniden kurulmak üzere sıfırlanır.");
        assertEquals(0, jdbc.queryForObject("select count(*) from game_metadata_provenance where game_id=? and field='DLC_PARENT'", Integer.class, dlcOfSource),
                "Eski DLC_PARENT gözlemi yeniden çözümlemeyi engellememeli.");
        assertEquals(unrelated, jdbc.queryForObject("select parent_game_id from games where id=?", UUID.class, dlcOfUnrelated),
                "İlgisiz DLC bağlantısı değişmez.");
        assertEquals(1, jdbc.queryForObject("select count(*) from game_metadata_provenance where game_id=? and field='DLC_PARENT'", Integer.class, dlcOfUnrelated));
    }

    @Test void abortedOperationLeavesDerivedDataUntouched() throws Exception {
        UUID source = sourceGame("29345");
        UUID target = targetGame();
        UUID dlc = game("DLC", "EXTERNAL", "DLC", "ACTIVE");
        jdbc.update("update games set parent_game_id=? where id=?", source, dlc);
        jdbc.update("insert into game_rating_projection(game_id,average_rating,rating_count,last_seen_scan,synced_at) values (?,7.5,2,1,now())", source);
        fake.prepareResults.put("library-service", GameIdentityParticipantPort.PrepareOutcome.rejected("GAME_REFERENCES_EXIST"));

        reassign(key(), "29345", source, target).andExpect(status().isConflict());

        assertEquals(source, jdbc.queryForObject("select parent_game_id from games where id=?", UUID.class, dlc));
        assertEquals(1, count("game_rating_projection"));
    }

    @Test void unexpectedFailureWhilePreparingAbortsInsteadOfLeavingTheBlockUntilTheStaleTimeout() throws Exception {
        UUID source = sourceGame("39345");
        UUID target = targetGame();
        fake.beforePrepare = name -> {
            if ("review-service".equals(name)) throw new IllegalStateException("beklenmeyen istemci hatası");
        };
        reassign(key(), "39345", source, target).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("GAME_IDENTITY_COORDINATION_UNAVAILABLE"));
        UUID operation = onlyOperation();
        assertEquals("ABORTED", state(operation), "Karar verilmeden çıkan operasyon PREPARING'de bırakılmaz.");
        assertEquals("COORDINATOR_ERROR", jdbc.queryForObject("select abort_reason from game_identity_operations", String.class));
        assertEquals(PARTICIPANTS, finalizeCalls("ABORTED"), "Hiç hazırlanmamış olanlar dahil herkes kararı alır.");
        assertEquals(source, mappedGame("39345"));
        assertFalse(operations.isBlocked(source));
    }

    // ---- token yardımcısı ----

    private static String serviceToken(String subject, String scope) throws Exception {
        Instant now = Instant.now();
        return AccountErasureTest.serviceToken(new JWTClaimsSet.Builder().issuer("ltz-auth").audience("game-service").subject(subject)
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(30)))
                .jwtID(UUID.randomUUID().toString()).claim("scope", scope));
    }
}
