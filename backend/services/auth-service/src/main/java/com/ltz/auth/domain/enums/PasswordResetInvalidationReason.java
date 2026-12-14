package com.ltz.auth.domain.enums;

/** Parola sıfırlama token'ının kullanılmadan geçersizleşme nedeni. */
public enum PasswordResetInvalidationReason {
    SUPERSEDED,
    DELIVERY_FAILED,
    // Parola başka yoldan değişti: eski e-postadaki bağlantı artık çalışmamalı.
    PASSWORD_CHANGED
}
