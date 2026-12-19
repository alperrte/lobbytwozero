package com.ltz.auth.infrastructure.client;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import com.ltz.auth.application.port.SecurityNotificationType;

/**
 * Geliştirme (Mailpit) için güvenlik bildirimi metinleri. Üretimde şablon Mail Service'indir (MAIL-08, MAIL-09). Metinler
 * parola, token veya bağlantı içermez; hesap sahibine ne olduğunu ve izinsizse ne yapacağını söyler (TR ve EN).
 * Metinler {@link DevMailTexts} üzerinden kaynak dosyasından gelir; eksik tür sınıf yüklenirken hata verir.
 */
final class SecurityNotificationTexts {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);
    private static final String BODY = DevMailTexts.get("notice.body");

    // Yeni bir bildirim türü eklenip metni unutulursa hata ilk e-postada değil, sınıf yüklenirken görülür.
    static {
        for (SecurityNotificationType type : SecurityNotificationType.values()) {
            text(type, "subject");
            text(type, "tr");
            text(type, "en");
        }
    }

    /** Nesnesi oluşturulmaz. */
    private SecurityNotificationTexts() {
    }

    /** Bildirim türünün e-posta konusu. */
    static String subject(SecurityNotificationType type) {
        return text(type, "subject");
    }

    /** Türkçe ve İngilizce metinle olay zamanını içeren gövde. */
    static String body(SecurityNotificationType type, Instant occurredAt) {
        return BODY.formatted(text(type, "tr"), text(type, "en"), WHEN.format(occurredAt));
    }

    /** Kaynak dosyasındaki bildirim metnini okur. */
    private static String text(SecurityNotificationType type, String part) {
        return DevMailTexts.get("notice." + type.name() + "." + part);
    }
}
