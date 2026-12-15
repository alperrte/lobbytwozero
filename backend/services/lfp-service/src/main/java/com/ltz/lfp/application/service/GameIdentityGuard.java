package com.ltz.lfp.application.service;

import com.ltz.lfp.domain.exception.GameIdentityException;
import com.ltz.lfp.infrastructure.persistence.repository.GameIdentityOperationRepository;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * GAME-26 yazma engeli. Yeni oyun ilişkisi yazan HER yol, yazımla aynı transaction'da {@link #requireWritable} çağırır:
 * oyun kilidini paylaşımlı alır (hazırlama özel alır) ve açık operasyon varsa 409 {@code
 * GAME_IDENTITY_OPERATION_IN_PROGRESS} döndürür. Mevcut ilişkiyi azaltan yollar (silme, bayrak kaldırma, hesap silme)
 * engellenmez.
 */
@Component
public class GameIdentityGuard {
    private final GameIdentityOperationRepository operations;

    public GameIdentityGuard(GameIdentityOperationRepository operations) { this.operations = operations; }

    /** Oyun için kimlik düzeltmesi sürüyorsa 409, denetlenemiyorsa 503 fırlatır. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireWritable(UUID gameId) {
        try {
            operations.limitLockWait();
            operations.lockGameShared(gameId);
            if (operations.isBlocked(gameId)) throw new GameIdentityException(409, GameIdentityException.IN_PROGRESS);
        } catch (DataAccessException error) {
            throw new GameIdentityException(503, GameIdentityException.UNAVAILABLE, error);
        }
    }
}
