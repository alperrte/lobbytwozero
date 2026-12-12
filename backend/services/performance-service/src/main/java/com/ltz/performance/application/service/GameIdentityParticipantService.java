package com.ltz.performance.application.service;

import com.ltz.performance.domain.exception.GameIdentityException;
import com.ltz.performance.infrastructure.persistence.repository.GameIdentityOperationRepository;
import com.ltz.performance.infrastructure.persistence.repository.GameIdentityOperationRepository.Scope;
import com.ltz.performance.infrastructure.persistence.repository.GameIdentityOperationRepository.Stored;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GAME-26 katılımcı tarafı (Game koordinatör). Hamza kararı (2026-12-12; Alper onayı BEKLİYOR): Performance, oyuna bağlı kayıtlarını
 * ({@code performance_sessions.game_id}, {@code performance_experiences.game_id}) SAYMAZ ve işlemi bu nedenle reddetmez; yeni
 * yazımlara engel de koymaz. Hazırlama bu yüzden her zaman PREPARED'dır ve Game bunu "referans yok" sayar. Servis yalnız protokolü sağlar: idempotent hazırlama,
 * kararın kalıcı kaydı, çelişen yeniden çağrıların reddi ve geç gelen hazırlamayı geçersiz kılan terminal kayıt (mezar taşı).
 */
@Service
public class GameIdentityParticipantService {
    public static final String PARTICIPANT = "performance-service";
    public static final int CONTRACT_VERSION = 1;
    static final String PREPARED = "PREPARED";
    static final String COMMITTED = "COMMITTED";
    static final String ABORTED = "ABORTED";
    private static final Set<String> KINDS = Set.of("REASSIGN", "SPLIT");

    private final GameIdentityOperationRepository operations;

    public GameIdentityParticipantService(GameIdentityOperationRepository operations) {
        this.operations = operations;
    }

    /** Değişmez operasyon gövdesi. */
    public record Body(int contractVersion, String kind, UUID sourceGameId, UUID targetGameId) {
        void validate() {
            if (contractVersion != CONTRACT_VERSION || kind == null || !KINDS.contains(kind) || sourceGameId == null
                    || targetGameId == null || sourceGameId.equals(targetGameId)) {
                throw new GameIdentityException(400, GameIdentityException.INVALID);
            }
        }

        boolean matches(Stored stored) {
            return kind.equals(stored.kind()) && sourceGameId.equals(stored.sourceGameId()) && targetGameId.equals(stored.targetGameId());
        }
    }

    /** Durum sorgusu. */
    public record Status(UUID operationId, String kind, UUID sourceGameId, UUID targetGameId, String state, Integer decisionVersion) { }

    /** Hazırlama: her zaman PREPARED; aynı operasyonun tekrarı aynı sonucu verir. */
    @Transactional(timeout = 4)
    public void prepare(UUID operationId, Body body) {
        validate(operationId, body);
        operations.limitLockWait();
        operations.lockOperation(operationId);
        var existing = operations.find(operationId);
        if (existing.isPresent()) {
            replay(existing.get(), body);
            return;
        }
        operations.insert(operationId, scope(body), PREPARED, null);
    }

    private static void replay(Stored stored, Body body) {
        if (!body.matches(stored)) {
            throw new GameIdentityException(409, GameIdentityException.OPERATION_CONFLICT);
        }
        // Geç gelen hazırlama terminal kaydı değiştiremez.
        if (!PREPARED.equals(stored.state())) {
            throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
        }
    }

    /** Kesin karar: COMMITTED veya ABORTED; aynı karar tekrarı idempotenttir, çelişen karar 409'dur. */
    @Transactional(timeout = 4)
    public String finalizeOperation(UUID operationId, Body body, String decision, int decisionVersion) {
        validate(operationId, body);
        if (!COMMITTED.equals(decision) && !ABORTED.equals(decision) || decisionVersion < 1) {
            throw new GameIdentityException(400, GameIdentityException.INVALID);
        }
        operations.limitLockWait();
        operations.lockOperation(operationId);
        var existing = operations.find(operationId);
        if (existing.isEmpty()) {
            return tombstone(operationId, body, decision, decisionVersion);
        }
        Stored stored = existing.get();
        if (!body.matches(stored)) {
            throw new GameIdentityException(409, GameIdentityException.OPERATION_CONFLICT);
        }
        if (PREPARED.equals(stored.state())) {
            operations.decide(operationId, decision, decisionVersion);
            return decision;
        }
        if (!stored.state().equals(decision)) {
            throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
        }
        return stored.state();
    }

    /** Hazırlama hiç ulaşmamış olabilir: iptal terminal kayıt bırakır ki gecikmiş hazırlama operasyonu yeniden açamasın. */
    private String tombstone(UUID operationId, Body body, String decision, int decisionVersion) {
        if (!ABORTED.equals(decision)) {
            throw new GameIdentityException(409, GameIdentityException.DECISION_CONFLICT);
        }
        operations.insert(operationId, scope(body), ABORTED, decisionVersion);
        return ABORTED;
    }

    @Transactional(readOnly = true, timeout = 4)
    public Status status(UUID operationId) {
        Objects.requireNonNull(operationId);
        Stored stored = operations.find(operationId)
                .orElseThrow(() -> new GameIdentityException(404, GameIdentityException.NOT_FOUND));
        return new Status(stored.operationId(), stored.kind(), stored.sourceGameId(), stored.targetGameId(), stored.state(),
                stored.decisionVersion());
    }

    private static Scope scope(Body body) {
        return new Scope(body.kind(), body.sourceGameId(), body.targetGameId());
    }

    private static void validate(UUID operationId, Body body) {
        if (operationId == null || body == null) {
            throw new GameIdentityException(400, GameIdentityException.INVALID);
        }
        body.validate();
    }
}
