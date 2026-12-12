package com.ltz.game.application.service;

import com.ltz.game.application.service.GameIdentityCoordinator.Command;
import com.ltz.game.application.service.GameIdentityCoordinator.Result;
import com.ltz.game.domain.exception.GameConflictException;
import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository.Operation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** GAME-26: kalıcı operasyon kaydının istemciye dönen sonuca/hataya çevrilmesi ve istek parmak izi. */
final class GameIdentityOutcomes {
    private static final String COMMITTED = "COMMITTED";
    private static final String ABORTED = "ABORTED";

    private GameIdentityOutcomes() { }

    /** Karar verilmiş operasyonun sonucu; karar yoksa 409 IN_PROGRESS, ABORTED ise nedenine göre hata. */
    static Result replay(Operation operation) {
        return switch (operation.state()) {
            case COMMITTED -> new Result(operation.operationId(), COMMITTED, operation.targetGameId());
            case ABORTED -> throw abortedFailure(operation);
            default -> throw new GameIdentityCoordinationException(409, GameIdentityCoordinationException.IN_PROGRESS,
                    operation.operationId());
        };
    }

    private static RuntimeException abortedFailure(Operation operation) {
        String reason = operation.abortReason();
        if ("GAME_REFERENCES_EXIST".equals(reason)) {
            return new GameIdentityCoordinationException(409, GameIdentityCoordinationException.REFERENCES_EXIST,
                    operation.operationId());
        }
        if ("PARTICIPANT_REJECTED".equals(reason)) {
            return new GameIdentityCoordinationException(409, GameIdentityCoordinationException.PARTICIPANT_REJECTED,
                    operation.operationId());
        }
        if ("MAPPING_CHANGED".equals(reason)) {
            return new GameConflictException("REFERENCE_MAPPING_CONFLICT");
        }
        return new GameIdentityCoordinationException(503, GameIdentityCoordinationException.UNAVAILABLE, operation.operationId());
    }

    /** Aynı idempotency anahtarının aynı gövdeyle geldiğini doğrulayan SHA-256 parmak izi. */
    static String fingerprint(Command command) {
        String canonical = String.join("|", command.kind(), command.provider(), command.externalId(),
                String.valueOf(command.expectedGameId()), String.valueOf(command.targetGameId()), command.evidence().strip(),
                String.valueOf(command.actorId()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
