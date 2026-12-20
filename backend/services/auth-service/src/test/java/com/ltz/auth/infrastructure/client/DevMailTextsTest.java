package com.ltz.auth.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** Metinler kaynak dosyasına taşındı: Türkçe harflerin, satır sonlarının ve yer tutucuların korunduğunu sabitler. */
class DevMailTextsTest {

    private static final String LINK = "https://ltz.example/x";
    private static final Pattern LINK_PATTERN = Pattern.compile(Pattern.quote(LINK));

    /** Doğrulama kodu metni Türkçe harfleri ve satır sonlarını korur. */
    @Test
    void dogrulamaKoduMetniTurkceHarfleriVeSatirSonlariniKorur() {
        assertThat(DevMailTexts.get("verification.subject"))
                .isEqualTo("LTZ e-posta doğrulama kodu / email verification code");
        assertThat(DevMailTexts.get("verification.body").formatted("123456", 10L)).isEqualTo("""
                LTZ doğrulama kodunuz: 123456
                Kod 10 dakika geçerlidir.

                Your LTZ verification code: 123456
                The code is valid for 10 minutes.
                """);
    }

    /** Bağlantılı metinler bağlantıyı iki dilde de taşır. */
    @Test
    void baglantiliMetinlerBaglantiyiIkiDildeDeTasir() {
        for (String key : new String[] {"password-reset.body", "account-deletion.body"}) {
            String body = DevMailTexts.get(key).formatted(LINK, 30L);

            assertThat(LINK_PATTERN.split(body, -1)).as(key).hasSize(3);
            assertThat(body).as(key).contains("30 dakika").contains("30 minutes").endsWith(".\n");
        }
    }

    /** Eksik metin anahtarı boş e-posta yerine hata verir. */
    @Test
    void eksikAnahtarBosEpostaYerineHataVerir() {
        assertThatThrownBy(() -> DevMailTexts.get("yok.boyle.anahtar"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("yok.boyle.anahtar");
    }
}
