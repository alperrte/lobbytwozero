package com.ltz.auth.application.port;

import java.time.Duration;
import java.util.UUID;

/**
 * Parola sıfırlama e-postası içeriği (MAIL-02). Bağlantı token'ı taşır; yalnız bellekte yaşar, hiçbir tabloya
 * veya log'a yazılmaz.
 *
 * @param idempotencyKey token kaydının kimliği; mükerrer gönderimi engeller (MAIL-14)
 * @param requestLocale isteğin arayüz dili ({@code tr}/{@code en}) ya da {@code null}; yalnız kayıtlı tercih yoksa kullanılır
 */
public record PasswordResetMail(UUID idempotencyKey, UUID accountId, String recipientEmail, String resetLink,
                                Duration validity, String requestLocale) {

    /** İstek dili olmadan e-posta isteği kurar. */
    public PasswordResetMail(UUID idempotencyKey, UUID accountId, String recipientEmail, String resetLink,
                             Duration validity) {
        this(idempotencyKey, accountId, recipientEmail, resetLink, validity, null);
    }

    /** İstek dilini ekleyerek kopya döner. */
    public PasswordResetMail withRequestLocale(String locale) {
        return new PasswordResetMail(idempotencyKey, accountId, recipientEmail, resetLink, validity, locale);
    }

    /** Alıcı adresi ve sıfırlama bağlantısı log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "PasswordResetMail[idempotencyKey=" + idempotencyKey + ", accountId=" + accountId
                + ", recipientEmail=***, resetLink=***, validity=" + validity + "]";
    }
}
