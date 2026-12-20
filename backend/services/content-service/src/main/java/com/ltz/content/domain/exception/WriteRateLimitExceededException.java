package com.ltz.content.domain.exception;

/**
 * Kullanıcı başına yazma sınırı aşıldı (docs/SECURITY.md §12). {@code WriteRateLimitInterceptor} istek denetleyiciye
 * ulaşmadan fırlatır; {@code retryAfterSeconds} pencerenin bitişine kalan süredir ve {@code GlobalExceptionHandler} bunu
 * {@code Retry-After} başlığıyla 429 olarak döner.
 */
public class WriteRateLimitExceededException extends RuntimeException {

	private final long retryAfterSeconds;

	public WriteRateLimitExceededException(long retryAfterSeconds) {
		super("Too many requests. Please retry later.");
		this.retryAfterSeconds = retryAfterSeconds;
	}

	public long getRetryAfterSeconds() {
		return retryAfterSeconds;
	}
}
