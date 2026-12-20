package com.ltz.auth.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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
public class AuthNotification extends LeasedDelivery {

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

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /** Şifreli alıcıyla, hemen teslim edilebilir bildirim satırı oluşturur. */
    @Builder
    private AuthNotification(UUID accountId, UUID idempotencyKey, String type,
                             byte[] recipientCiphertext, byte[] recipientNonce, short keyVersion,
                             String requestLocale, Instant now) {
        super(now, now);
        this.accountId = accountId;
        this.idempotencyKey = idempotencyKey;
        this.type = type;
        this.recipientCiphertext = recipientCiphertext.clone();
        this.recipientNonce = recipientNonce.clone();
        this.keyVersion = keyVersion;
        this.requestLocale = requestLocale;
        this.occurredAt = now;
    }
}
