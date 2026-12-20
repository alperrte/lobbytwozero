package com.ltz.user.domain.exception;

/** Hız sınırı aşıldı; istemci {@code retryAfterSeconds} sonra yeniden deneyebilir ({@code Retry-After} başlığı). */
public class RateLimitedException extends UserException {

    private final long retryAfterSeconds;

    /** Hata kodu ve bekleme süresiyle oluşturur. */
    public RateLimitedException(UserErrorCode errorCode, long retryAfterSeconds) {
        super(errorCode);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** Yeniden denemeden önce beklenecek saniye. */
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
