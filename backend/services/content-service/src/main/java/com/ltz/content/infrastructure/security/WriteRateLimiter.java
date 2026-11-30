package com.ltz.content.infrastructure.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.ltz.content.domain.exception.WriteRateLimitExceededException;

/**
 * Kullanıcı ve işlem sınıfı başına sabit pencereli sayaç (docs/SECURITY.md §12). Sayaçlar bu örneğin belleğindedir (tek
 * örnekli kurulum; Gateway ve user-service sayaçları gibi). Bellek sınırlıdır: kayıt sayısı eşiği aşınca süresi dolmuş
 * pencereler silinir.
 */
public class WriteRateLimiter {

	private static final int PURGE_THRESHOLD = 10_000;

	private final Clock clock;
	private final Map<Key, Window> windows = new ConcurrentHashMap<>();

	public WriteRateLimiter(Clock clock) {
		this.clock = clock;
	}

	/** İşlem sınıfı: adı sayaç anahtarıdır. */
	public record Rule(String name, int limit, Duration window) {
	}

	private record Key(UUID userId, String rule) {
	}

	private record Window(long endsAtMillis, int count) {
	}

	/** Sınır aşıldıysa {@link WriteRateLimitExceededException}; reddedilen istek de sayılır. */
	public void acquire(UUID userId, Rule rule) {
		long now = clock.millis();
		if (windows.size() > PURGE_THRESHOLD) {
			windows.values().removeIf(window -> window.endsAtMillis() <= now);
		}
		Window window = windows.compute(new Key(userId, rule.name()),
				(key, current) -> current == null || current.endsAtMillis() <= now
						? new Window(now + rule.window().toMillis(), 1)
						: new Window(current.endsAtMillis(), Math.min(current.count() + 1, rule.limit() + 1)));
		if (window.count() > rule.limit()) {
			throw new WriteRateLimitExceededException(Math.max(1, (window.endsAtMillis() - now + 999) / 1000));
		}
	}
}
