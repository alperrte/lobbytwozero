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

	/** Kayıt sayısı bu değeri aşınca süresi dolmuş pencereler temizlenir (bellek sınırı). */
	private static final int PURGE_THRESHOLD = 10_000;
	/** Milisaniyeyi saniyeye çevirme böleni. */
	private static final long MILLIS_PER_SECOND = 1000;
	/** Tam bölme öncesi eklenerek saniyeye YUKARI yuvarlamayı sağlayan değer (bölenden bir eksik). */
	private static final long ROUND_UP_MILLIS = MILLIS_PER_SECOND - 1;

	private final Clock clock;
	/** Anahtar (kullanıcı, işlem sınıfı); değer o anki pencerenin bitişi ve sayacı. */
	private final Map<Key, Window> windows = new ConcurrentHashMap<>();

	public WriteRateLimiter(Clock clock) {
		this.clock = clock;
	}

	/** İşlem sınıfı: adı sayaç anahtarıdır; {@code window} süresi içinde en çok {@code limit} istek kabul edilir. */
	public record Rule(String name, int limit, Duration window) {
	}

	/** Sayaç anahtarı: kullanıcı ve işlem sınıfı adı. */
	private record Key(UUID userId, String rule) {
	}

	/** Açık pencere: bitiş anı (epoch ms) ve içindeki istek sayısı. */
	private record Window(long endsAtMillis, int count) {
	}

	/**
	 * İsteği sayar. Sınır aşıldıysa {@link WriteRateLimitExceededException} fırlatır; reddedilen istek de sayılır, bu yüzden
	 * sürekli denemek pencereyi uzatmaz ama kullanıcıyı pencere bitene kadar reddeder. Sayaç sınırın bir fazlasında durur
	 * (aşım zaten bellidir; sayaç taşmaz). Hata, kalan süreyi saniyeye yukarı yuvarlanmış ve en az 1 olarak taşır
	 * ({@code Retry-After} için).
	 */
	public void acquire(UUID userId, Rule rule) {
		long now = clock.millis();
		// Kayıt şişmesin diye eşik aşılınca yalnız süresi dolmuş pencereler silinir; canlı pencerelere dokunulmaz.
		if (windows.size() > PURGE_THRESHOLD) {
			windows.values().removeIf(window -> window.endsAtMillis() <= now);
		}
		// compute atomiktir: aynı kullanıcı ve işlem sınıfı için eşzamanlı istekler sayacı kaybetmeden sıralanır.
		// Pencere yoksa ya da bitmişse yeni pencere 1 ile başlar; aksi halde bitiş sabit kalır, sayaç artar.
		Window window = windows.compute(new Key(userId, rule.name()),
				(key, current) -> current == null || current.endsAtMillis() <= now
						? new Window(now + rule.window().toMillis(), 1)
						: new Window(current.endsAtMillis(), Math.min(current.count() + 1, rule.limit() + 1)));
		if (window.count() > rule.limit()) {
			throw new WriteRateLimitExceededException(Math.max(1, (window.endsAtMillis() - now + ROUND_UP_MILLIS) / MILLIS_PER_SECOND));
		}
	}
}
