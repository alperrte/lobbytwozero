package com.ltz.content.application.service;

import com.ltz.content.domain.exception.GameIdentityException;
import com.ltz.content.infrastructure.persistence.repository.GameIdentityOperationRepository;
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
	 * Oyuna yeni ilişki yazılabilir mi denetler. {@code MANDATORY}: çağıranın transaction'ı zorunludur, çünkü advisory kilit
	 * yalnız transaction sonuna kadar tutulur; kilidin yazımla aynı transaction'da olması "sayım sonrası yazım" yarışını
	 * kapatır.
	 *
	 * <p>Fail-closed: kilit ya da sorgu hatasında yazma izni verilmez, 503 döner (engelin var olup olmadığı bilinmiyorsa
	 * yazım engellenir).
	 *
	 * @throws GameIdentityException oyun açık bir kimlik operasyonunda ise 409, denetim yapılamazsa 503
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireWritable(UUID gameId) {
		try {
			// Kilit beklemesi sınırlıdır: hazırlama özel kilidi tutuyorsa yazım süresiz asılı kalmaz, zaman aşımı 503 olur.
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
