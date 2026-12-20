package com.ltz.mail.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import com.ltz.mail.application.port.PayloadCipherPort.PayloadCipherException;
import com.ltz.mail.infrastructure.config.CryptoProperties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Yük şifrelemesinin birim testleri. */
class AesGcmPayloadCipherTest {

    private static final byte[] PLAIN = "123456".getBytes(StandardCharsets.UTF_8);

    private final AesGcmPayloadCipher cipher = cipher((byte) 1);
    private final UUID id = UUID.randomUUID();

    /** Şifreli içerik aynı kayıtta çözülür; her şifreleme farklı çıktı verir. */
    @Test
    void sifrelenenIcerikAyniKayittaCozulurVeHerSeferindeFarklidir() {
        byte[] first = cipher.encrypt(id, PLAIN);

        assertThat(cipher.decrypt(id, cipher.currentKeyVersion(), first)).isEqualTo(PLAIN);
        assertThat(first).isNotEqualTo(cipher.encrypt(id, PLAIN));
    }

    /** Başka kayıt, başka anahtar, kurcalanmış veri ve bilinmeyen sürüm çözülmez. */
    @Test
    void baskaKayitBaskaAnahtarKurcalamaVeBilinmeyenSurumCozulmez() {
        byte[] encrypted = cipher.encrypt(id, PLAIN);
        byte[] tampered = encrypted.clone();
        tampered[tampered.length - 1] ^= 1;
        short version = cipher.currentKeyVersion();

        assertFails(() -> cipher.decrypt(UUID.randomUUID(), version, encrypted));
        assertFails(() -> cipher((byte) 2).decrypt(id, version, encrypted));
        assertFails(() -> cipher.decrypt(id, version, tampered));
        assertFails(() -> cipher.decrypt(id, (short) (version + 1), encrypted));
        assertFails(() -> cipher.decrypt(id, version, new byte[12]));
        assertFails(() -> cipher.decrypt(id, version, null));
    }

    /** Parmak izi aynı girdide sabittir ve anahtara bağlıdır. */
    @Test
    void parmakIziAnahtaraBaglidir() {
        assertThat(cipher.fingerprint("istek")).hasSize(64).isEqualTo(cipher.fingerprint("istek"))
                .isNotEqualTo(cipher.fingerprint("baska")).isNotEqualTo(cipher((byte) 2).fingerprint("istek"));
    }

    /** Boş, Base64 olmayan veya kısa anahtarla servis açılmaz. */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Base64 değil!", "a2lzYQ=="})
    void gecersizAnahtarlaServisAcilmaz(String key) {
        CryptoProperties properties = new CryptoProperties(key);

        assertThatThrownBy(() -> new AesGcmPayloadCipher(properties)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_PAYLOAD_ENCRYPTION_KEY");
    }

    /** İşlemin şifre çözme hatası verdiğini doğrular. */
    private static void assertFails(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(PayloadCipherException.class);
    }

    /** Tek değerle doldurulmuş 32 baytlık anahtarla şifreleyici kurar. */
    private static AesGcmPayloadCipher cipher(byte fill) {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, fill);
        return new AesGcmPayloadCipher(new CryptoProperties(Base64.getEncoder().encodeToString(key)));
    }
}
