package com.ltz.auth.domain.exception;

/** Eşzamanlı parola hash'i sınırı dolduğunda istek reddedilir; bellek tükenmesi önlenir. */
public class PasswordHashingCapacityExceededException extends RuntimeException {

    /** Sabit mesajlı hata. */
    public PasswordHashingCapacityExceededException() {
        super("Password hashing capacity exceeded");
    }
}
