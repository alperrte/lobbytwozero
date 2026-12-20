package com.ltz.community.application.port;

import java.time.Instant;

import com.ltz.community.domain.entity.Post;

/** Türlü içerik kotasını eşzamanlı isteklerde de atomik uygular. */
public interface GameContentQuotaPort {

	/**
	 * Gönderiyi, {@code since} sonrasında oluşturulan türlü içerik sayısı {@code maximum}'dan azsa kaydeder; kota
	 * denetimi ve kayıt eşzamanlı isteklerde de tek adımda yürür. Kota dolmuşsa {@code TooManyGameContentException} fırlatır.
	 */
	Post saveWithinQuota(Post post, Instant since, int maximum);
}
