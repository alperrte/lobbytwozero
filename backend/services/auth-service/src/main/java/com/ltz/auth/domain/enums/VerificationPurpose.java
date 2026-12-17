package com.ltz.auth.domain.enums;

/** E-posta kodunun amacı; kod yalnız üretildiği amaç için kullanılabilir. */
public enum VerificationPurpose {
    EMAIL_VERIFICATION,
    EMAIL_CHANGE,
    /** Parolasız (Google/Steam) hesabın ilk parolasını belirlemesi; kod hesabın doğrulanmış adresine gider. */
    PASSWORD_SET
}
