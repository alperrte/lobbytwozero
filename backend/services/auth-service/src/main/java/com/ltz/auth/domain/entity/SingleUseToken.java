package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * E-postayla gönderilen tek kullanımlık, süreli token'ların ortak yaşam döngüsü: bir kez tüketilir ya da geçersiz kılınır,
 * süresi dolunca kullanılamaz. Yalnız özeti saklanır. Geçersiz kılma nedeni token türüne özeldir ve alt sınıfta tutulur.
 */
@MappedSuperclass
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class SingleUseToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Getter(AccessLevel.NONE)
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    protected SingleUseToken(UUID accountId, String tokenHash, Instant now, Instant expiresAt) {
        this.accountId = accountId;
        this.tokenHash = tokenHash;
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    /** Kullanılmamış ve geçersiz kılınmamış mı. */
    public boolean isActive() {
        return consumedAt == null && invalidatedAt == null;
    }

    /** Aktif ve süresi dolmamış mı. */
    public boolean isUsableAt(Instant now) {
        return isActive() && now.isBefore(expiresAt);
    }

    /** Token'ı kullanıldı işaretler; aktif değilse hata. */
    public void consume(Instant now) {
        requireActive();
        consumedAt = now;
    }

    protected void markInvalidated(Instant now) {
        requireActive();
        invalidatedAt = now;
    }

    private void requireActive() {
        if (!isActive()) {
            throw new IllegalStateException(getClass().getSimpleName() + " is no longer active");
        }
    }
}
