package com.ltz.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ltz.auth.domain.enums.VerificationPurpose;
import com.ltz.auth.infrastructure.config.VerificationProperties;

/** Doğrulama kodlarının anahtarlı özetlenmesini ve anahtar rotasyonunu sınar. */
class VerificationCodeHasherTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final VerificationPurpose PURPOSE = VerificationPurpose.EMAIL_VERIFICATION;

    /** Aynı girdinin aynı hex özeti verdiğini ve özetin açık kodu içermediğini doğrular. */
    @Test
    void ayniGirdiAyniOzetiUretirOzetHexVeAcikKoduIcermez() {
        VerificationCodeHasher hasher = hasherWithKeyBytes(32);

        String hash = hasher.hash(ACCOUNT, PURPOSE, "012345");

        assertThat(hash).matches("^[0-9a-f]{64}$").doesNotContain("012345")
                .isEqualTo(hasher.hash(ACCOUNT, PURPOSE, "012345"));
    }

    /** Kod, hesap ya da anahtar değişince özetin de değiştiğini doğrular. */
    @Test
    void ozetKodaHesabaVeAnahtaraBaglidir() {
        VerificationCodeHasher hasher = hasherWithKeyBytes(32);
        String hash = hasher.hash(ACCOUNT, PURPOSE, "012345");

        assertThat(hasher.hash(ACCOUNT, PURPOSE, "012346")).isNotEqualTo(hash);
        assertThat(hasher.hash(UUID.randomUUID(), PURPOSE, "012345")).isNotEqualTo(hash);
        assertThat(hasherWithKeyBytes(32).hash(ACCOUNT, PURPOSE, "012345")).isNotEqualTo(hash);
    }

    /** Kısa anahtarın reddedildiğini ve hata mesajına anahtarın yazılmadığını doğrular. */
    @Test
    void kisaAnahtarReddedilirMesajAnahtariIcermez() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        VerificationProperties shortKeyProperties = properties(shortKey);

        assertThatThrownBy(() -> new VerificationCodeHasher(shortKeyProperties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(shortKey)
                .hasNoCause();
    }

    /** Base64 olmayan anahtarın reddedildiğini ve hata mesajına yazılmadığını doğrular. */
    @Test
    void base64OlmayanAnahtarReddedilirMesajAnahtariIcermez() {
        String invalidKey = "not base64 $$$ value";
        VerificationProperties invalidKeyProperties = properties(invalidKey);

        assertThatThrownBy(() -> new VerificationCodeHasher(invalidKeyProperties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(invalidKey)
                .hasNoCause();
    }

    /** Ayar nesnesi metne çevrilince anahtarın maskelendiğini doğrular. */
    @Test
    void ayarNesnesininMetinGosterimiAnahtariMaskeler() {
        String key = randomKey(32);

        assertThat(properties(key).toString()).doesNotContain(key).contains("hmacKey=***");
    }

    /**
     * Rotasyonda karşılaştırmanın eski anahtarı da kapsadığını, yeni özetlerin güncel anahtarla üretildiğini
     * doğrular.
     */
    @Test
    void rotasyondaKarsilastirmaOzetleriGuncelVeOncekiAnahtariKapsarYeniOzetGuncelleUretilir() {
        String oldKey = randomKey(32);
        String newKey = randomKey(32);
        UUID accountId = UUID.randomUUID();
        VerificationCodeHasher before = new VerificationCodeHasher(properties(oldKey));
        VerificationCodeHasher rotated = new VerificationCodeHasher(
                new VerificationProperties(Duration.ofMinutes(10), 5, Duration.ofSeconds(60), 5, newKey, oldKey));

        String legacyCode = before.hash(accountId, VerificationPurpose.EMAIL_CHANGE, "123456");
        String legacyValue = before.hash("RECOVERY_CODE", "x:ABCDE");

        assertThat(rotated.allHashes(accountId, VerificationPurpose.EMAIL_CHANGE, "123456")).hasSize(2)
                .contains(legacyCode).first().isEqualTo(rotated.hash(accountId, VerificationPurpose.EMAIL_CHANGE, "123456"));
        assertThat(rotated.allHashes("RECOVERY_CODE", "x:ABCDE")).hasSize(2).contains(legacyValue)
                .first().isEqualTo(rotated.hash("RECOVERY_CODE", "x:ABCDE"));
        assertThat(rotated.hash("RECOVERY_CODE", "x:ABCDE")).isNotEqualTo(legacyValue);
    }

    /** Önceki anahtar yoksa tek özet döndüğünü, zayıf önceki anahtarın reddedildiğini doğrular. */
    @Test
    void oncekiAnahtarYoksaYalnizGuncelOzetDonerGecersizOncekiAnahtarReddedilir() {
        VerificationCodeHasher single = new VerificationCodeHasher(properties(randomKey(32)));
        assertThat(single.allHashes("D", "v")).hasSize(1);
        assertThat(new VerificationCodeHasher(new VerificationProperties(Duration.ofMinutes(10), 5, Duration.ofSeconds(60), 5,
                randomKey(32), "  ")).allHashes("D", "v")).hasSize(1);

        String shortKey = randomKey(16);
        VerificationProperties shortPreviousKey = new VerificationProperties(Duration.ofMinutes(10), 5,
                Duration.ofSeconds(60), 5, randomKey(32), shortKey);
        assertThatThrownBy(() -> new VerificationCodeHasher(shortPreviousKey))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining(shortKey).hasNoCause();
    }

    /** Verilen uzunlukta rastgele anahtarlı özetleyici kurar. */
    private static VerificationCodeHasher hasherWithKeyBytes(int bytes) {
        return new VerificationCodeHasher(properties(randomKey(bytes)));
    }

    /** Verilen uzunlukta rastgele anahtarı base64 olarak üretir. */
    private static String randomKey(int bytes) {
        byte[] key = new byte[bytes];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    /** Verilen anahtarla, önceki anahtarı olmayan doğrulama ayarı kurar. */
    private static VerificationProperties properties(String key) {
        return new VerificationProperties(Duration.ofMinutes(10), 5, Duration.ofSeconds(60), 5, key, null);
    }
}
