package com.ltz.game.application.service;

import com.ltz.game.application.port.GameIdentityParticipantPort;
import com.ltz.game.application.port.GameIdentityParticipantPort.Body;
import com.ltz.game.application.port.GameIdentityParticipantPort.PrepareOutcome;
import com.ltz.game.domain.exception.GameConflictException;
import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import com.ltz.game.domain.exception.GameNotFoundException;
import com.ltz.game.domain.exception.ReferenceMappingConflictException;
import com.ltz.game.infrastructure.config.GameIdentityCoordinationProperties;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityLocalReferenceRepository;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository.Operation;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository.Participant;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * GAME-26 koordinatörü: REASSIGN/SPLIT için iki aşamalı (prepare → kalıcı karar → finalize) protokol.
 *
 * <p>Sıra: (1) tek transaction'da idempotency, eşleme, oyun kilitleri, yerel referans sıfırlığı ve kalıcı operasyon kaydı;
 * (2) transaction DIŞINDA bütün katılımcılara prepare; (3) tek transaction'da karar: tüm ACK'ler ve yerel sıfırlık yeniden
 * doğrulanır, eşleme + audit + önbellek temizliği + COMMITTED birlikte commit edilir; hata/referans varsa önce ABORTED commit
 * edilir; (4) karar kalıcı teslim kuyruğuyla bütün katılımcılara (prepare'i zaman aşımına uğrayanlar dahil) iletilir. Ağ çağrıları
 * Game DB transaction'ı içinde yapılmaz. Karar yalnız bir kez ve PREPARING durumundan verilir; sonradan değişmez.
 */
@Service
public class GameIdentityCoordinator {
    private static final Logger LOG = LoggerFactory.getLogger(GameIdentityCoordinator.class);
    private static final String COMMITTED = "COMMITTED";
    private static final String ABORTED = "ABORTED";
    private static final String PREPARED = "PREPARED";
    private static final String REFERENCES_EXIST = "GAME_REFERENCES_EXIST";
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(5);
    /** Bu denemeden itibaren her başarısız teslim WARN olarak izlenir (operasyonlar için tek gözlemlenebilirlik sinyali). */
    private static final int ALERT_ATTEMPTS = 5;

    /** Yönetici isteği; kimlik doğrulaması ve ADMIN denetimi çağıranındır. */
    public record Command(String kind, String provider, String externalId, UUID expectedGameId, UUID targetGameId,
            String evidence, String idempotencyKey, UUID actorId) { }

    /** Başarılı sonuç: SPLIT'te {@code gameId} yeni oyun, REASSIGN'da hedef oyundur. */
    public record Result(UUID operationId, String state, UUID gameId) { }

    /** Yönetici durum görünümü; kişisel veri ya da kanıt metni içermez. */
    public record Status(UUID operationId, String kind, String state, String abortReason, UUID sourceGameId, UUID targetGameId,
            List<ParticipantStatus> participants) { }

    public record ParticipantStatus(String participant, String prepareState, String finalizeState, int finalizeAttempts) { }

    /** Karar işleminin iç sinyali: transaction geri alınır, ardından ABORTED kalıcı yazılır. */
    private static final class AbortDecision extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String reason;

        AbortDecision(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }
    }

    private record Begin(Operation operation, boolean created) { }

    private final GameIdentityCoordinationProperties properties;
    private final GameIdentityOperationRepository operations;
    private final GameIdentityLocalReferenceRepository localReferences;
    private final GameIdentityService identity;
    private final GameIdentityParticipantPort participantsPort;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public GameIdentityCoordinator(GameIdentityCoordinationProperties properties, GameIdentityOperationRepository operations,
            GameIdentityLocalReferenceRepository localReferences, GameIdentityService identity,
            GameIdentityParticipantPort participantsPort, TransactionTemplate transaction, Clock clock) {
        this.properties = properties;
        this.operations = operations;
        this.localReferences = localReferences;
        this.identity = identity;
        this.participantsPort = participantsPort;
        this.transaction = transaction;
        this.clock = clock;
    }

    public boolean enabled() {
        return properties.enabled();
    }

    /** İşlemi baştan sona yürütür; aynı idempotency anahtarı ve gövde aynı sonucu verir (tekrar yeni SPLIT oluşturmaz). */
    public Result execute(Command command) {
        if (!properties.enabled()) {
            throw new GameIdentityCoordinationException(503, GameIdentityCoordinationException.UNAVAILABLE);
        }
        Begin begin = startOperation(command);
        Operation operation = begin == null ? null : begin.operation();
        if (operation == null) {
            throw new GameIdentityCoordinationException(503, GameIdentityCoordinationException.UNAVAILABLE);
        }
        if (!begin.created()) {
            return GameIdentityOutcomes.replay(operation);
        }
        drive(operation);
        return GameIdentityOutcomes.replay(operations.find(operation.operationId()).orElseThrow());
    }

    /** Yönetici durum sorgusu. */
    public Status status(UUID operationId) {
        Operation operation = operations.find(operationId)
                .orElseThrow(() -> new GameIdentityCoordinationException(404, GameIdentityCoordinationException.NOT_FOUND));
        List<ParticipantStatus> participants = operations.participants(operationId).stream()
                .map(p -> new ParticipantStatus(p.participant(), p.prepareState(), p.finalizeState(), p.finalizeAttempts())).toList();
        return new Status(operation.operationId(), operation.kind(), operation.state(), operation.abortReason(),
                operation.sourceGameId(), operation.targetGameId(), participants);
    }

    /** Katılımcıların kurtarma sorgusu yanıtı: PENDING (karar yok), COMMITTED ya da ABORTED. */
    public record Decision(int contractVersion, UUID operationId, String kind, UUID sourceGameId, UUID targetGameId,
            List<String> participants, String state, Integer decisionVersion) { }

    /**
     * Kurtarma sorgusu: yalnız bu operasyonun kayıtlı katılımcısının servis kimliği ({@code svc:<ad>}) kabul edilir. Bilinmeyen
     * operasyon 404'tür; karar yoksa PENDING döner (katılımcı engeli tutar).
     */
    public Decision decision(UUID operationId, String callerSubject) {
        Operation operation = operations.find(operationId)
                .orElseThrow(() -> new GameIdentityCoordinationException(404, GameIdentityCoordinationException.NOT_FOUND));
        List<String> names = operations.participants(operationId).stream().map(Participant::participant).toList();
        if (callerSubject == null || !callerSubject.startsWith("svc:") || !names.contains(callerSubject.substring(4))) {
            throw new AccessDeniedException("Servis bu operasyonun katılımcısı değil.");
        }
        return new Decision(1, operationId, operation.kind(), operation.sourceGameId(), operation.targetGameId(), names,
                operation.preparing() ? "PENDING" : operation.state(), operation.decisionVersion());
    }

    // ---- 1. Başlangıç ----

    /** Kilit zaman aşımı veya DB erişim hatasında hiçbir kayıt oluşmaz; çağıran güvenle yeniden deneyebilir (503). */
    private Begin startOperation(Command command) {
        try {
            return transaction.execute(_ -> begin(command));
        } catch (TransientDataAccessException | DataAccessResourceFailureException | CannotCreateTransactionException error) {
            LOG.warn("GAME-26 operasyon başlatılamadı ({}); kayıt oluşmadı.", error.getClass().getSimpleName());
            throw new GameIdentityCoordinationException(503, GameIdentityCoordinationException.UNAVAILABLE, error);
        }
    }

    private Begin begin(Command command) {
        operations.limitLockWait();
        operations.lockKey(command.idempotencyKey());
        String fingerprint = GameIdentityOutcomes.fingerprint(command);
        Optional<Operation> existing = operations.findByKey(command.idempotencyKey());
        if (existing.isPresent()) {
            if (!existing.get().fingerprint().equals(fingerprint)) {
                throw new GameIdentityCoordinationException(409, GameIdentityCoordinationException.IDEMPOTENCY_CONFLICT);
            }
            return new Begin(existing.get(), false);
        }
        boolean split = "SPLIT".equals(command.kind());
        UUID source = command.expectedGameId();
        UUID target = split ? UUID.randomUUID() : command.targetGameId();
        if (target == null || source.equals(target)) {
            throw new GameIdentityCoordinationException(400, GameIdentityCoordinationException.INVALID);
        }
        lockInOrder(source, target);
        if (operations.hasOpenOverlap(source, target)) {
            throw new GameIdentityCoordinationException(409, GameIdentityCoordinationException.IN_PROGRESS);
        }
        identity.verifyForCoordination(command.kind(), command.provider(), command.externalId(), source, target,
                new GameIdentityService.Verification(command.actorId(), command.evidence()));
        if (localReferences.count(source) + localReferences.count(target) > 0) {
            throw new GameIdentityCoordinationException(409, GameIdentityCoordinationException.REFERENCES_EXIST);
        }
        Operation created = new Operation(UUID.randomUUID(), command.idempotencyKey(), fingerprint, command.kind(),
                command.provider(), command.externalId(), source, target, command.actorId(), command.evidence().strip(),
                "PREPARING", null, null, 0, null, null);
        operations.insert(created);
        operations.insertParticipants(created.operationId(), properties.participants());
        return new Begin(created, true);
    }

    private void lockInOrder(UUID first, UUID second) {
        UUID low = first.compareTo(second) <= 0 ? first : second;
        UUID high = low.equals(first) ? second : first;
        operations.lockGameExclusive(low);
        operations.lockGameExclusive(high);
    }

    // ---- 2-3. Hazırlama ve karar ----

    /**
     * Hazırlama + karar + teslim. Beklenmeyen bir hata karar vermeden çıkarsa operasyon PREPARING'de kalır ve katılımcılar engeli
     * tutar; bu yüzden iptal denenir. İptal yalnız hâlâ PREPARING olan operasyona karar yazar: commit gerçekte yapılmışsa
     * (ör. bağlantı commit yanıtında koptuysa) karar değişmez ve teslim COMMITTED olarak sürer. İptal de yapılamazsa
     * kurtarma işçisi ({@link #abortStale()}) süresi dolunca iptal eder.
     */
    private void drive(Operation operation) {
        try {
            prepareAndDecide(operation);
        } catch (RuntimeException error) {
            LOG.warn("GAME-26 operasyon sürücüsü beklenmedik hata verdi ({}); iptal deneniyor.", error.getClass().getSimpleName());
            try {
                abort(operation.operationId(), "COORDINATOR_ERROR");
            } catch (RuntimeException abortError) {
                LOG.warn("GAME-26 iptal yazılamadı ({}); kurtarma işçisi sonlandıracak.", abortError.getClass().getSimpleName());
            }
        }
        try {
            deliver(operation.operationId());
        } catch (RuntimeException error) {
            LOG.warn("GAME-26 ilk karar teslimi tamamlanamadı ({}); kurtarma işçisi yeniden deneyecek.", error.getClass().getSimpleName());
        }
    }

    private void prepareAndDecide(Operation operation) {
        Body body = body(operation);
        String failure = null;
        for (Participant participant : operations.participants(operation.operationId())) {
            PrepareOutcome outcome = participantsPort.prepare(participant.participant(), body);
            operations.markPrepare(operation.operationId(), participant.participant(), outcome.result().name(), outcome.error());
            failure = failureReason(outcome);
            if (failure != null) {
                break;
            }
        }
        if (failure != null) {
            abort(operation.operationId(), failure);
        } else {
            commit(operation);
        }
    }

    private static String failureReason(PrepareOutcome outcome) {
        return switch (outcome.result()) {
            case PREPARED -> null;
            case REJECTED -> REFERENCES_EXIST.equals(outcome.error()) ? REFERENCES_EXIST : "PARTICIPANT_REJECTED";
            case FAILED -> "PARTICIPANT_UNAVAILABLE";
        };
    }

    private void commit(Operation operation) {
        try {
            transaction.executeWithoutResult(_ -> commitLocal(operation.operationId()));
        } catch (AbortDecision abort) {
            abort(operation.operationId(), abort.reason);
        } catch (GameConflictException | ReferenceMappingConflictException | GameNotFoundException error) {
            abort(operation.operationId(), "MAPPING_CHANGED");
        } catch (DataAccessException | IllegalArgumentException error) {
            LOG.warn("GAME-26 yerel commit başarısız ({}); operasyon iptal ediliyor.", error.getClass().getSimpleName());
            abort(operation.operationId(), "LOCAL_COMMIT_FAILED");
        }
    }

    /** Karar transaction'ı: kilitler, yeniden doğrulama, mutasyon, audit ve COMMITTED kararı birlikte. */
    private void commitLocal(UUID operationId) {
        operations.limitLockWait();
        Operation current = operations.find(operationId).orElseThrow();
        lockInOrder(current.sourceGameId(), current.targetGameId());
        current = operations.lockForDecision(operationId).orElseThrow();
        if (!current.preparing()) {
            return; // başka bir yol (kurtarma işçisi) kararı zaten verdi; değişmez
        }
        for (Participant participant : operations.participants(operationId)) {
            if (!PREPARED.equals(participant.prepareState())) {
                throw new AbortDecision("PARTICIPANT_UNAVAILABLE");
            }
        }
        if (localReferences.count(current.sourceGameId()) + localReferences.count(current.targetGameId()) > 0) {
            throw new AbortDecision(REFERENCES_EXIST);
        }
        identity.applyCoordinated(current.kind(), current.provider(), current.externalId(), current.sourceGameId(),
                current.targetGameId(), new GameIdentityService.Verification(current.actorId(), current.evidence()));
        if (!operations.decide(operationId, COMMITTED, null)) {
            throw new IllegalStateException("Karar yarışı kaybedildi.");
        }
    }

    /** Kalıcı ABORTED kararı; zaten verilmiş bir karar değişmez. */
    void abort(UUID operationId, String reason) {
        transaction.executeWithoutResult(_ -> {
            operations.limitLockWait();
            operations.lockForDecision(operationId).filter(Operation::preparing)
                    .ifPresent(_ -> operations.decide(operationId, ABORTED, reason));
        });
    }

    // ---- 4. Teslim ----

    /**
     * Kararı henüz onaylamamış katılımcılara iletir. Kiralama alınamazsa başka bir işçi sahiplenmiştir ve atlanır. Çit değeri,
     * kiralaması düşmüş eski bir işçinin sonucu yazmasını engeller.
     */
    void deliver(UUID operationId) {
        Optional<Long> fence = operations.claim(operationId, owner(), properties.leaseTtl());
        if (fence.isEmpty()) {
            return;
        }
        try {
            Operation operation = operations.find(operationId).orElseThrow();
            if (operation.preparing()) {
                return;
            }
            deliverPending(operation, fence.get());
        } finally {
            operations.release(operationId, fence.get());
        }
    }

    private void deliverPending(Operation operation, long fence) {
        Body body = body(operation);
        int version = operation.decisionVersion() == null ? 1 : operation.decisionVersion();
        for (Participant participant : operations.participants(operation.operationId())) {
            if (!"PENDING".equals(participant.finalizeState()) || !participant.due()) {
                continue;
            }
            boolean acknowledged = participantsPort.finalizeDecision(participant.participant(), body, operation.state(), version);
            if (acknowledged) {
                operations.markDelivered(operation.operationId(), participant.participant(), fence);
            } else {
                operations.markDeliveryFailed(operation.operationId(), participant.participant(), fence, "DELIVERY_FAILED",
                        backoff(participant.finalizeAttempts()));
                if (participant.finalizeAttempts() + 1 >= ALERT_ATTEMPTS) {
                    // Katılımcı karar çağrısına ulaşılamıyor: katılımcıdaki engel çözücü işçi ya da elle müdahaleyle kalkar.
                    LOG.warn("GAME-26 karar teslimi tekrar tekrar başarısız: operasyon={} katılımcı={} karar={} deneme={}",
                            operation.operationId(), participant.participant(), operation.state(), participant.finalizeAttempts() + 1);
                }
            }
        }
    }

    private Duration backoff(int attempts) {
        long factor = 1L << Math.min(attempts, 10);
        Duration delay = BASE_BACKOFF.multipliedBy(factor);
        return delay.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : delay;
    }

    // ---- Kurtarma işçisinin kullandığı girişler ----

    /** Karar verilmemiş, süresi dolmuş operasyonları sahiplenip iptal eder; yeniden başlatma sonrası da çalışır. */
    public int abortStale() {
        int aborted = 0;
        for (UUID id : operations.staleOpen(properties.staleAfter(), properties.batchSize())) {
            Optional<Long> fence = operations.claim(id, owner(), properties.leaseTtl());
            if (fence.isEmpty()) {
                continue;
            }
            try {
                abort(id, "COORDINATOR_TIMEOUT");
                aborted++;
            } finally {
                operations.release(id, fence.get());
            }
        }
        return aborted;
    }

    /** Kararı verilmiş operasyonların bekleyen teslimlerini yeniden dener. */
    public int redeliver() {
        List<UUID> pending = operations.undelivered(properties.batchSize());
        pending.forEach(this::deliver);
        return pending.size();
    }

    // ---- Yardımcılar ----

    private static Body body(Operation operation) {
        return new Body(operation.operationId(), operation.kind(), operation.sourceGameId(), operation.targetGameId());
    }

    private static String owner() {
        return "game-" + Long.toHexString(ProcessHandle.current().pid()) + "-" + Long.toHexString(Thread.currentThread().threadId());
    }
}
