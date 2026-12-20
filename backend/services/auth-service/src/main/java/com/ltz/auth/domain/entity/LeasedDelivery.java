package com.ltz.auth.domain.entity;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Yeniden denenen teslim satırlarının ortak zamanlaması. Çalışan satırı "kiralar" (nextAttemptAt'i ileri alır); böylece çöken bir
 * işlemci işi kaybetmez, yalnız kira süresi dolunca tekrar denenir. Hata sonrası üstel geri çekilme uygulanır.
 */
@MappedSuperclass
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class LeasedDelivery {

    private static final int MAX_BACKOFF_SHIFT = 20;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 64)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** {@code firstAttemptAt}: bu ana kadar satır işlenmez (ilk deneme zamanı). */
    protected LeasedDelivery(Instant firstAttemptAt, Instant now) {
        this.nextAttemptAt = firstAttemptAt;
        this.createdAt = now;
    }

    /** Denemeyi başlatır ve satırı kira süresi boyunca başka işlemciye görünmez kılar. */
    public void claim(Instant now, Duration lease) {
        attempts++;
        nextAttemptAt = now.plus(lease);
    }

    /** Hatayı kaydeder ve sonraki denemeyi üstel geri çekilmeyle planlar: initialBackoff * 2^(deneme-1), en fazla maxBackoff. */
    public void fail(Instant now, String errorCode, Duration initialBackoff, Duration maxBackoff) {
        lastError = errorCode;
        Duration backoff = initialBackoff.multipliedBy(1L << Math.clamp(attempts - 1L, 0, MAX_BACKOFF_SHIFT));
        nextAttemptAt = now.plus(backoff.compareTo(maxBackoff) > 0 ? maxBackoff : backoff);
    }

    protected void clearLastError() {
        lastError = null;
    }
}
