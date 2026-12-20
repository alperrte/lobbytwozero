package com.ltz.mail.application.port;

import java.util.UUID;

/**
 * SMTP'ye verilecek hazır e-posta. İçerik (kod/bağlantı) taşıdığı için {@code toString()} yalnız kayıt kimliğini
 * gösterir;
 * kayıt loga ya da hata mesajına girmemelidir.
 */
public record OutgoingMail(UUID messageId, String to, String subject, String text, String html) {

    /** Yalnız kayıt kimliğini gösterir; alıcı, konu ve içerik gizlidir. */
    @Override
    public String toString() {
        return "OutgoingMail[messageId=" + messageId + ", to=***, subject=***, text=***, html=***]";
    }
}
