package com.ltz.auth.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Teslim bekleyen güvenlik bildirimi. Alıcı adresi yalnız şifreli tutulur; teslim edilen satır silinir. */
@Entity
@Table(name = "auth_notification_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthNotification {

    private static final int MAX_BACKOFF_SHIFT = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private UUID idempotencyKey;

    @Column(name = "notification_type", nullable = false, updatable = false, length = 32)
    private String type;

    @Column(name = "recipient_ciphertext", nullable = false, updatable = false)
    private byte[] recipientCiphertext;

    @Column(name = "recipient_nonce", nullable = false, updatable = false)
    private byte[] recipientNonce;

    @Column(name = "key_version", nullable = false, updatable = false)
    private short keyVersion;

    @Column(name = "request_locale", updatable = false, length = 8)
    private String requestLocale;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 64)
    private String lastError;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Şifreli alıcıyla, hemen teslim edilebilir bildirim satırı oluşturur. */
    @Builder
    private AuthNotification(UUID accountId, UUID idempotencyKey, String type,
                             byte[] recipientCiphertext, byte[] recipientNonce, short keyVersion,
                             String requestLocale, Instant now) {
        this.accountId = accountId;
        this.idempotencyKey = idempotencyKey;
        this.type = type;
        this.recipientCiphertext = recipientCiphertext.clone();
        this.recipientNonce = recipientNonce.clone();
        this.keyVersion = keyVersion;
        this.requestLocale = requestLocale;
        this.nextAttemptAt = now;
        this.occurredAt = now;
        this.createdAt = now;
    }

    /** Satırı bir teslim denemesi için kiralar; kira dolmadan başka kopya aynı satırı almaz. */
    public void claim(Instant now, Duration lease) {
        attempts++;
        nextAttemptAt = now.plus(lease);
    }

    /** Hatayı kaydeder ve sonraki denemeyi üstel geri çekilmeyle planlar. */
    public void fail(Instant now, String errorCode, Duration initialBackoff, Duration maxBackoff) {
        lastError = errorCode;
        Duration backoff = initialBackoff.multipliedBy(1L << Math.clamp(attempts - 1L, 0, MAX_BACKOFF_SHIFT));
        nextAttemptAt = now.plus(backoff.compareTo(maxBackoff) > 0 ? maxBackoff : backoff);
    }
}
