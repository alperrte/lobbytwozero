package com.ltz.game.application.service;

import com.ltz.game.domain.exception.GameIdentityCoordinationException;
import com.ltz.game.infrastructure.persistence.repository.GameIdentityOperationRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Game'in kendi yazıcıları için GAME-26 yazma engeli. Yeni ilişki yazan yol, yazımla AYNI transaction'da oyunun advisory kilidini
 * paylaşımlı alır ve açık (PREPARING) bir kimlik operasyonu olup olmadığına bakar; koordinatör aynı kilidi özel aldığından
 * "sayım sonrası yazım" ya da "engel sonrası yazım" oluşamaz. İlişki azaltan yollar bu denetimden geçmez.
 */
@Service
public class GameIdentityLocalGuard {
    private final GameIdentityOperationRepository operations;

    public GameIdentityLocalGuard(GameIdentityOperationRepository operations) {
        this.operations = operations;
    }

    /** Engelli oyunda 409 {@code GAME_IDENTITY_OPERATION_IN_PROGRESS}; çağıranın transaction'ı içinde çalışmak zorundadır. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireWritable(UUID gameId) {
        operations.limitLockWait();
        operations.lockGameShared(gameId);
        if (operations.isBlocked(gameId)) {
            throw new GameIdentityCoordinationException(409, GameIdentityCoordinationException.IN_PROGRESS);
        }
    }
}
