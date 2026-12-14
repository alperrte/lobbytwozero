package com.ltz.auth.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Metinler kaynak dosyasına taşındı: Türkçe harflerin, satır sonlarının ve yer tutucuların korunduğunu sabitler. */
class DevMailTextsTest {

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

    @Test
    void baglantiliMetinlerBaglantiyiIkiDildeDeTasir() {
        for (String key : new String[] {"password-reset.body", "account-deletion.body"}) {
            String body = DevMailTexts.get(key).formatted("https://ltz.example/x", 30L);

            assertThat(body.split("https://ltz.example/x", -1)).as(key).hasSize(3);
            assertThat(body).as(key).contains("30 dakika").contains("30 minutes").endsWith(".\n");
        }
    }

    @Test
    void eksikAnahtarBosEpostaYerineHataVerir() {
        assertThatThrownBy(() -> DevMailTexts.get("yok.boyle.anahtar"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("yok.boyle.anahtar");
    }
}
