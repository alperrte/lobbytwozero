package com.ltz.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.ltz.user.domain.exception.UserErrorCode;
import com.ltz.user.domain.exception.UserException;

/** Profil metni ve liste alanlarının doğrulama kuralları (veritabanı gerektirmez). */
class ProfileTextTest {

    // ------------------------------------------------------------ görünen ad

    /** Görünen ad kırpılır, boşluklar birleşir ve NFC'ye çevrilir. */
    @Test
    void gorunenAdKirpilirBosluklarBirlestirilirUnicodeNfcOlur() {
        assertThat(ProfileText.displayName("  Gölge   Avcı  ")).isEqualTo("Gölge Avcı");
        // "e" + birleşik aksan → tek karakterli "é"
        assertThat(ProfileText.displayName("Café")).isEqualTo("Café");
    }

    /** Boş ya da yalnız boşluklu ad, alanı temizleme sayılır. */
    @Test
    void gorunenAdBosVeyaYalnizBosluksaTemizlemeSayilir() {
        assertThat(ProfileText.displayName(null)).isNull();
        assertThat(ProfileText.displayName("")).isNull();
        assertThat(ProfileText.displayName("   ")).isNull();
    }

    /** Uzunluk sınırı karaktere değil kod noktasına göredir. */
    @Test
    void gorunenAdUzunlukKodNoktasiIleSayilir() {
        assertThat(ProfileText.displayName("ab")).isEqualTo("ab");
        assertThat(ProfileText.displayName("a".repeat(32))).hasSize(32);
        // 32 emoji = 32 kod noktası (64 char) → kabul
        assertThat(ProfileText.displayName("😀".repeat(32))).isNotNull();
        assertThatCode("a", UserErrorCode.INVALID_DISPLAY_NAME, () -> ProfileText.displayName("a"));
        assertThatCode("33", UserErrorCode.INVALID_DISPLAY_NAME, () -> ProfileText.displayName("a".repeat(33)));
        assertThatCode("33 emoji", UserErrorCode.INVALID_DISPLAY_NAME, () -> ProfileText.displayName("😀".repeat(33)));
    }

    /** Yeni görünen ad en çok 15 kod noktasıdır. */
    @Test
    void yeniGorunenAdEnCok15KodNoktasiOlur() {
        ProfileText.requireNewDisplayName("a".repeat(15));
        ProfileText.requireNewDisplayName("😀".repeat(15));
        assertThatCode("16", UserErrorCode.INVALID_DISPLAY_NAME,
                () -> ProfileText.requireNewDisplayName("a".repeat(16)));
        assertThatCode("16 emoji", UserErrorCode.INVALID_DISPLAY_NAME,
                () -> ProfileText.requireNewDisplayName("😀".repeat(16)));
    }

    /** Küfürlü biyografi reddedilir; masum kelimeler yakalanmaz. */
    @Test
    void yeniBiyografiKufurIcermez() {
        for (String value : List.of("Ben bir orospu cocuguyum", "SİKTİR git", "what the fuck", "s.i.k")) {
            assertThatCode(value, UserErrorCode.BIO_NOT_ALLOWED, () -> ProfileText.requireNewBio(value));
        }
        // Kelime bazlı: masum kelimeler ve çok satırlı düz metin yakalanmaz.
        for (String value : List.of("Klasik oyunları severim", "Amasya'dan\nGöktuğ", "SIK SIK oynarım")) {
            ProfileText.requireNewBio(value);
        }
    }

    /** Küfürlü görünen ad reddedilir; masum kelimeler yakalanmaz. */
    @Test
    void yeniGorunenAdKufurIcermez() {
        for (String value : List.of("Orospu Cocugu", "SİKTİR", "s.i.k", "5iktir", "fuckboy", "Big Shiiit")) {
            assertThatCode(value, UserErrorCode.DISPLAY_NAME_NOT_ALLOWED, () -> ProfileText.requireNewDisplayName(value));
        }
        // Kelime bazlı: masum kelimeler ve Türkçe "ı" ile yazılan "sık" yakalanmaz.
        for (String value : List.of("Klasik Oyuncu", "Akşam Kuşu", "SIK SIK", "Amasya", "Göktuğ")) {
            ProfileText.requireNewDisplayName(value);
        }
    }

    /** Gizli, kontrol ve yön değiştiren karakterler reddedilir. */
    @Test
    void gorunenAdGizliVeYonDegistirenKarakterlerReddedilir() {
        String[] forbidden = {"Ad\u202Esoyad", "Ad\u200Bsoyad", "Ad\u0000soyad", "Ad\tsoyad", "Ad\nsoyad",
                "Ad soyad", "Adsoyad", "Ad soyad", "Ad﻿soyad"};
        for (String value : forbidden) {
            assertThatCode(value, UserErrorCode.INVALID_DISPLAY_NAME, () -> ProfileText.displayName(value));
        }
    }

    // ------------------------------------------------------------ biyografi

    /** Biyografide satır sonları korunur ve {@code \n} olarak normalize edilir. */
    @Test
    void biyografiSatirSonlariNormalizeEdilirAmaIzinlidir() {
        assertThat(ProfileText.bio("bir\r\niki\riki")).isEqualTo("bir\niki\niki");
        assertThat(ProfileText.bio("  \n  ")).isNull();
    }

    /** Biyografi uzunluk sınırı ve yasak karakterler. */
    @Test
    void biyografiSinirVeYasakKarakter() {
        assertThat(ProfileText.bio("b".repeat(500))).hasSize(500);
        assertThatCode("501", UserErrorCode.INVALID_BIO, () -> ProfileText.bio("b".repeat(501)));
        assertThatCode("bidi", UserErrorCode.INVALID_BIO, () -> ProfileText.bio("merhaba\u202Edünya"));
        assertThatCode("tab", UserErrorCode.INVALID_BIO, () -> ProfileText.bio("a\tb"));
    }

    /** HTML içeriği dönüştürülmeden düz metin kalır. */
    @Test
    void biyografiHtmlDuzMetinOlarakKalir() {
        assertThat(ProfileText.bio("<script>alert(1)</script>")).isEqualTo("<script>alert(1)</script>");
    }

    // ------------------------------------------------------------ ülke

    /** Ülke kodu büyük harfe çevrilir; boş değer temizlemedir. */
    @Test
    void ulkeIsoKoduBuyukHarfeCevrilir() {
        assertThat(ProfileText.country("tr")).isEqualTo("TR");
        assertThat(ProfileText.country(" De ")).isEqualTo("DE");
        assertThat(ProfileText.country("")).isNull();
        assertThat(ProfileText.country(null)).isNull();
    }

    /** ISO listesinde olmayan ülke kodu reddedilir. */
    @Test
    void ulkeGecersizKodReddedilir() {
        for (String value : List.of("ZZ", "TUR", "T", "1A", "T R")) {
            assertThatCode(value, UserErrorCode.INVALID_COUNTRY, () -> ProfileText.country(value));
        }
    }

    // ------------------------------------------------------------ oyuncu türleri

    /** Oyuncu türleri büyük harfe çevrilir ve yinelenenler birleşir. */
    @Test
    void oyuncuTurleriBuyukHarfeCevrilirYinelenenlerBirlesir() {
        assertThat(ProfileText.playerTypes(List.of("casual", "CASUAL", " story "))).containsExactly("CASUAL", "STORY");
        assertThat(ProfileText.playerTypes(List.of())).isEmpty();
    }

    /** Genişletilmiş oyuncu türleri kabul edilir. */
    @Test
    void oyuncuTurleriGenisletilmisDegerleriKabulEder() {
        assertThat(ProfileText.playerTypes(List.of("team_player", "SPEEDRUNNER")))
                .containsExactly("TEAM_PLAYER", "SPEEDRUNNER");
        for (String type : List.of("EXPLORER", "COMPLETIONIST", "STRATEGIST", "CREATIVE", "HARDCORE")) {
            assertThat(ProfileText.playerTypes(List.of(type))).containsExactly(type);
        }
    }

    /** Beşten fazla ya da bilinmeyen oyuncu türü reddedilir. */
    @Test
    void oyuncuTurleriBestenFazlaVeBilinmeyenReddedilir() {
        assertThat(ProfileText.playerTypes(List.of("CASUAL", "STORY", "SOCIAL", "EXPLORER", "CREATIVE"))).hasSize(5);
        assertThatCode("6", UserErrorCode.INVALID_PLAYER_TYPES,
                () -> ProfileText.playerTypes(List.of("CASUAL", "STORY", "SOCIAL", "EXPLORER", "CREATIVE", "HARDCORE")));
        assertThatCode("bilinmeyen", UserErrorCode.INVALID_PLAYER_TYPES,
                () -> ProfileText.playerTypes(List.of("WIZARD")));
        assertThatCode("null", UserErrorCode.INVALID_PLAYER_TYPES,
                () -> ProfileText.playerTypes(java.util.Arrays.asList("CASUAL", null)));
    }

    // ------------------------------------------------------------ tür ve platform kodları

    /** Tür ve platform kodları küçük harfe çevrilip benzersizleştirilir. */
    @Test
    void kodlarKucukHarfeCevrilirBenzersizYapilir() {
        assertThat(ProfileText.favoriteGenres(List.of("RPG", "rpg", " Action-Adventure ", "co_op")))
                .containsExactly("rpg", "action-adventure", "co_op");
        assertThat(ProfileText.favoritePlatforms(List.of("PC", "ps5"))).containsExactly("pc", "ps5");
    }

    /** Geçersiz biçimli ya da sınırı aşan kodlar reddedilir. */
    @Test
    void kodlarGecersizBicimVeSinirReddedilir() {
        for (String value : List.of("", "-rpg", "rpg!", "r p g", "rp\ng", "a".repeat(49), "tür")) {
            assertThatCode(value, UserErrorCode.INVALID_FAVORITE_GENRES, () -> ProfileText.favoriteGenres(List.of(value)));
        }
        List<String> eleven = IntStream.range(0, 11).mapToObj(i -> "g" + i).toList();
        assertThatCode("11", UserErrorCode.INVALID_FAVORITE_GENRES, () -> ProfileText.favoriteGenres(eleven));
        assertThat(ProfileText.favoriteGenres(eleven.subList(0, 10))).hasSize(10);
        assertThatCode("platform", UserErrorCode.INVALID_FAVORITE_PLATFORMS,
                () -> ProfileText.favoritePlatforms(List.of("PC!")));
    }

    /** İşlemin beklenen hata koduyla başarısız olduğunu doğrular. */
    private static void assertThatCode(String label, UserErrorCode expected, Runnable action) {
        assertThatThrownBy(action::run).as(label)
                .isInstanceOfSatisfying(UserException.class, exception -> assertThat(exception.errorCode()).isEqualTo(expected));
    }
}
