package com.ltz.community.application.service;

import com.ltz.community.domain.exception.GameIdentityException;
import com.ltz.community.infrastructure.persistence.repository.GameIdentityOperationRepository;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * GAME-26 yazma engeli. Yeni oyun ilişkisi yazan HER yol, yazımla aynı transaction'da {@link #requireWritable} çağırır: oyun kilidini
 * paylaşımlı alır (hazırlama özel alır) ve açık operasyon varsa 409 {@code GAME_IDENTITY_OPERATION_IN_PROGRESS} döndürür.
 * Mevcut ilişkiyi azaltan yollar (silme, bayrak kaldırma, hesap silme) engellenmez.
 */
@Component
public class GameIdentityGuard {
	private final GameIdentityOperationRepository operations;

	public GameIdentityGuard(GameIdentityOperationRepository operations) { this.operations = operations; }

	/**
	 * Oyuna yeni ilişki yazılabilir mi? Yazımla aynı transaction'da çağrılmalıdır (aksi halde hata verir). Oyun kilidi
	 * paylaşımlı alınır; oyun açık bir operasyonun kaynağı ya da hedefiyse 409, kilit/veritabanı sorununda 503 döner.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireWritable(UUID gameId) {
		try {
			operations.limitLockWait();
			operations.lockGameShared(gameId);
			if (operations.isBlocked(gameId)) {
				throw new GameIdentityException(409, GameIdentityException.IN_PROGRESS);
			}
		} catch (DataAccessException error) {
			throw new GameIdentityException(503, GameIdentityException.UNAVAILABLE, error);
		}
	}
}
