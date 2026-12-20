package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.UUID;

import com.ltz.auth.domain.enums.PasswordResetInvalidationReason;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Tek kullanımlık, süreli parola sıfırlama token'ı; yalnız özeti saklanır. */
@Entity
@Table(name = "password_reset_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PasswordResetToken extends SingleUseToken {

    @Enumerated(EnumType.STRING)
    @Column(name = "invalidation_reason", length = 32)
    private PasswordResetInvalidationReason invalidationReason;

    private PasswordResetToken(UUID accountId, String tokenHash, Instant now, Instant expiresAt) {
        super(accountId, tokenHash, now, expiresAt);
    }

    /** Yeni parola sıfırlama token'ı kaydı oluşturur. */
    public static PasswordResetToken issue(UUID accountId, String tokenHash, Instant now, Instant expiresAt) {
        return new PasswordResetToken(accountId, tokenHash, now, expiresAt);
    }

    /** Token'ı nedeniyle birlikte geçersiz kılar; aktif değilse hata. */
    public void invalidate(PasswordResetInvalidationReason reason, Instant now) {
        markInvalidated(now);
        invalidationReason = reason;
    }
}
