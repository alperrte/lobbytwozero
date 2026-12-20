package com.ltz.mail.application.service;

/** Gönderime hazır e-posta içeriği (kod/bağlantı içerir; loga yazılmaz). */
public record RenderedMail(String subject, String html, String text) {

    /** Konu ve gövde kod ya da bağlantı içerebildiği için tamamını gizler. */
    @Override
    public String toString() {
        return "RenderedMail[subject=***, html=***, text=***]";
    }
}
