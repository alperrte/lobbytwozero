package com.ltz.auth.domain.entity;

import java.time.Instant;
import java.util.UUID;

import com.ltz.auth.domain.enums.CodeInvalidationReason;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** E-postayla gönderilen tek kullanımlık, süreli hesap silme onay token'ı; yalnız özeti saklanır. */
@Entity
@Table(name = "account_deletion_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountDeletionToken extends SingleUseToken {

    @Enumerated(EnumType.STRING)
    @Column(name = "invalidation_reason", length = 32)
    private CodeInvalidationReason invalidationReason;

    private AccountDeletionToken(UUID accountId, String tokenHash, Instant now, Instant expiresAt) {
        super(accountId, tokenHash, now, expiresAt);
    }

    /** Yeni silme onay token'ı kaydı oluşturur. */
    public static AccountDeletionToken issue(UUID accountId, String tokenHash, Instant now, Instant expiresAt) {
        return new AccountDeletionToken(accountId, tokenHash, now, expiresAt);
    }

    /** Token'ı nedeniyle birlikte geçersiz kılar; aktif değilse hata. */
    public void invalidate(CodeInvalidationReason reason, Instant now) {
        markInvalidated(now);
        invalidationReason = reason;
    }
}
