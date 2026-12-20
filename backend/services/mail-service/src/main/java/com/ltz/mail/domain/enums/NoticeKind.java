package com.ltz.mail.domain.enums;

/** Bilgilendirme türü; e-postanın renk dilini belirler (etiket metni mail/texts dosyalarındadır). */
public enum NoticeKind {
    INFO("accent"),
    SUCCESS("success"),
    WARNING("warn"),
    DANGER("danger");

    private final String color;

    /** Bildirim türünü renk anahtarıyla eşler. */
    NoticeKind(String color) {
        this.color = color;
    }

    /** {@code MailBlocks} renk anahtarı: accent, warn, danger, success. */
    public String color() {
        return color;
    }
}
