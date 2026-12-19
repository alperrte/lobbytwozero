package com.ltz.auth.infrastructure.client;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.springframework.core.io.ClassPathResource;

/**
 * Geliştirme e-postalarının metinlerini {@code mail/dev-texts.properties} dosyasından okur; metinler Java koduna gömülü
 * değildir. Dosya sınıf yüklenirken bir kez okunur. Eksik dosya ya da anahtar, boş e-posta göndermek yerine hata verir.
 */
final class DevMailTexts {

    private static final Properties TEXTS = load();

    /** Nesnesi oluşturulmaz. */
    private DevMailTexts() {
    }

    /** Anahtarın metnini döner; yoksa hata. */
    static String get(String key) {
        String text = TEXTS.getProperty(key);
        if (text == null) {
            throw new IllegalStateException("Missing development mail text: " + key);
        }
        return text;
    }

    /** Metin dosyasını UTF-8 olarak yükler. */
    private static Properties load() {
        Properties texts = new Properties();
        // UTF-8 açıkça verilir: Properties'in InputStream sürümü ISO-8859-1 okur ve Türkçe harfleri bozar.
        try (Reader reader = new InputStreamReader(
                new ClassPathResource("mail/dev-texts.properties").getInputStream(), StandardCharsets.UTF_8)) {
            texts.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException("Development mail texts cannot be read", exception);
        }
        return texts;
    }
}
