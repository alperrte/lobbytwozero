package com.ltz.content.application.service;

import com.ltz.content.domain.entity.ContentModerationAction;
import com.ltz.content.domain.exception.InvalidContentRequestException;

/**
 * Moderasyon kararının gerekçe metnini doğrular. Haber ({@link ContentModerationService}) ve haber yorumu
 * ({@link NewsCommentModerationService}) kararları aynı kuralı paylaşır: gerekçe boş olamaz ve
 * {@link ContentModerationAction#REASON_MAX_LENGTH} karakteri aşamaz (sütun sınırı ile aynıdır).
 */
final class ModerationReason {

	private ModerationReason() {
	}

	/**
	 * Gerekçeyi kırpar ve uzunluğunu denetler. Kırpma, uzunluk denetiminden önce yapılır: yalnız boşluktan oluşan gerekçe
	 * "boş" sayılır ve baştaki/sondaki boşluklar sınırı tüketmez.
	 *
	 * @throws InvalidContentRequestException gerekçe null, boş ya da çok uzunsa
	 */
	static String clean(String raw) {
		String reason = raw == null ? "" : raw.strip();
		if (reason.isEmpty() || reason.length() > ContentModerationAction.REASON_MAX_LENGTH) {
			throw new InvalidContentRequestException("The reason must be 1-" + ContentModerationAction.REASON_MAX_LENGTH
					+ " characters.");
		}
		return reason;
	}
}
