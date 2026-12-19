package com.ltz.mail.application.service;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

import org.springframework.core.io.ClassPathResource;

import com.ltz.mail.domain.enums.MailLocale;
import com.ltz.mail.domain.enums.NoticeKind;

/**
 * Şablon dosyalarında olmayan ortak e-posta metinleri (alt bilgi, düğme yedeği, bildirim etiketleri);
 * {@code mail/texts.<dil>.properties} dosyasından okunur. Metin değiştirmek için Java koduna dokunmak gerekmez.
 *
 * @param footerCopyright telif satırı; {@code %d} yıldır
 */
record MailTexts(String buttonFallback, String footerTagline, String footerReason, String footerLegal,
                 String footerCopyright, Map<NoticeKind, String> noticeLabels) {

    /** Etiket haritasını değiştirilemez kopya olarak saklar. */
    MailTexts {
        noticeLabels = Map.copyOf(noticeLabels);
    }

    /** Dilin ortak metin dosyasını classpath'ten UTF-8 okur. */
    static MailTexts load(MailLocale locale) {
        String name = "mail/texts." + locale.code() + ".properties";
        Properties properties = new Properties();
        // Reader ile okunur; InputStream ile okunsaydı Türkçe karakterler bozulurdu (ISO-8859-1 varsayılır).
        try (Reader reader = new InputStreamReader(new ClassPathResource(name).getInputStream(),
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException("Mail texts could not be read: " + name, exception);
        }
        return from(name, properties);
    }

    /** Okunan özelliklerden metin nesnesini kurar; her bildirim türü için etiket zorunludur. */
    static MailTexts from(String name, Properties properties) {
        Map<NoticeKind, String> labels = new EnumMap<>(NoticeKind.class);
        for (NoticeKind kind : NoticeKind.values()) {
            labels.put(kind, required(name, properties, "notice.label." + kind.name()));
        }
        return new MailTexts(required(name, properties, "button.fallback"),
                required(name, properties, "footer.tagline"), required(name, properties, "footer.reason"),
                required(name, properties, "footer.legal"), required(name, properties, "footer.copyright"), labels);
    }

    /** Eksik metin boş e-posta üretmesin diye uygulama açılışta durur. */
    private static String required(String name, Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Mail texts " + name + " is missing key: " + key);
        }
        return value;
    }
}
