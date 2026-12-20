package com.ltz.mail.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.ltz.mail.domain.exception.MailErrorCode;
import com.ltz.mail.domain.exception.MailException;
import com.ltz.mail.infrastructure.config.LinkProperties;

/** E-posta bağlantı politikası: açık yönlendirme / kimlik avı yüzeyi (C012). Saf birim testi, Spring gerekmez. */
class LinkPolicyTest {

    /** Verilen izinli hostlarla bağlantı politikası kurar. */
    private static LinkPolicy policy(String... allowedHosts) {
        return new LinkPolicy(new LinkProperties(List.of(allowedHosts)));
    }

    /** Bağlantının reddedildiğini doğrular. */
    private static void assertRejected(LinkPolicy policy, String link) {
        assertThatThrownBy(() -> policy.requireAllowed(link)).isInstanceOf(MailException.class);
    }

    /** İzinli host'a {@code https} bağlantı kabul edilir. */
    @Test
    void izinliHostHttpsIleKabulEdilir() {
        assertThatCode(() -> policy("ltz.example").requireAllowed("https://ltz.example/verify?token=abc"))
                .doesNotThrowAnyException();
    }

    /** Host karşılaştırması büyük/küçük harfe bakmaz. */
    @Test
    void hostKarsilastirmasiBuyukKucukHarfeDuyarsizdir() {
        assertThatCode(() -> policy("LTZ.example").requireAllowed("https://Ltz.EXAMPLE/x")).doesNotThrowAnyException();
    }

    /** İzinsiz host, yanlış şema, kimlik bilgisi ve bozuk biçim reddedilir. */
    @ParameterizedTest
    @ValueSource(strings = {
            "https://evil.example/verify",
            "https://ltz.example.evil.example/verify",
            "https://evilltz.example/verify",
            "https://ltz.example@evil.example/verify",
            "https://user:pass@ltz.example/verify",
            "http://ltz.example/verify",
            "javascript:alert(1)",
            "ftp://ltz.example/file",
            "//ltz.example/verify",
            "/verify",
            "ltz.example/verify",
            "https://",
            "not a url"
    })
    void izinsizHostSemaKimlikBilgisiVeBicimHataliBaglantilarReddedilir(String link) {
        assertRejected(policy("ltz.example"), link);
    }

    /** Boş veya {@code null} bağlantı reddedilir. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void bosBaglantiReddedilir(String link) {
        assertRejected(policy("ltz.example"), link);
    }

    /** 512 karakter kabul, 513 karakter ret. */
    @Test
    void enFazla512KarakterKabulEdilir() {
        String base = "https://ltz.example/?q=";
        String atLimit = base + "a".repeat(LinkPolicy.MAX_LENGTH - base.length());
        assertThatCode(() -> policy("ltz.example").requireAllowed(atLimit)).doesNotThrowAnyException();
        assertRejected(policy("ltz.example"), atLimit + "a");
    }

    /** İzinli liste boşken yalnız yerel adresler kabul edilir. */
    @Test
    void izinliListeBossaYalnizYerelAdresKabulEdilir() {
        LinkPolicy local = policy();
        assertThatCode(() -> local.requireAllowed("http://localhost:5001/verify")).doesNotThrowAnyException();
        assertThatCode(() -> local.requireAllowed("http://127.0.0.1:5001/verify")).doesNotThrowAnyException();
        assertThatCode(() -> local.requireAllowed("https://localhost/verify")).doesNotThrowAnyException();
        assertRejected(local, "https://ltz.example/verify");
    }

    /** İzinli liste doluyken yerel adres kabul edilmez. */
    @Test
    void izinliListeVarkenYerelAdresKabulEdilmez() {
        assertRejected(policy("ltz.example"), "http://localhost:5001/verify");
    }

    /** Ret hatası {@code INVALID_LINK} kodunu taşır. */
    @Test
    void reddedilenBaglantiInvalidLinkKoduIleDoner() {
        assertThatThrownBy(() -> policy("ltz.example").requireAllowed("https://evil.example"))
                .isInstanceOfSatisfying(MailException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(MailErrorCode.INVALID_LINK));
    }
}
