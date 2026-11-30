package com.ltz.content.domain.exception;

/** Kullanıcı başına yazma sınırı aşıldı (docs/SECURITY.md §12). */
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
