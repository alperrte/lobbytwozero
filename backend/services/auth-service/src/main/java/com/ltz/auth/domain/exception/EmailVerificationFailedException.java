package com.ltz.auth.domain.exception;

/**
 * Bilinmeyen e-posta, yanlış, süresi dolmuş, tüketilmiş veya deneme hakkı bitmiş kod için tek hata.
 * Nedeni ayırt etmemek hesap varlığının sızmasını engeller.
 */
public class EmailVerificationFailedException extends RuntimeException {

    /** Ayrıntı taşımayan sabit mesajlı hata. */
    public EmailVerificationFailedException() {
        super("Email verification failed");
    }
}
