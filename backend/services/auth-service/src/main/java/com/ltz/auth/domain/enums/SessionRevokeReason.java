package com.ltz.auth.domain.enums;

/** Oturumun neden kapatıldığı; denetim ve sorun ayıklama için saklanır. */
public enum SessionRevokeReason {
    LOGOUT,
    LOGOUT_ALL,
    // Kullanılmış refresh token tekrar geldi: çalınmış olabilir.
    REFRESH_REUSE,
    ACCOUNT_INACTIVE,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    ROLE_CHANGED,
    ACCOUNT_DELETION,
    EMAIL_CHANGED
}
