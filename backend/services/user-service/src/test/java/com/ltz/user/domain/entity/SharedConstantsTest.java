package com.ltz.user.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ltz.user.domain.enums.MediaKind;

/** Birden çok yerde kullanılan sabitlerin sözleşmedeki değerlerini korur (veritabanı gerektirmez). */
class SharedConstantsTest {

    /** Kullanıcı adı deseni Auth'un kuralıyla aynıdır. */
    @Test
    void kullaniciAdiBicimiAuthKuraliylaAynidir() {
        assertThat(UserProfile.USERNAME_FORMAT.matcher("abc").matches()).isTrue();
        assertThat(UserProfile.USERNAME_FORMAT.matcher("Oyuncu_42").matches()).isTrue();
        assertThat(UserProfile.USERNAME_FORMAT.matcher("ab").matches()).isFalse();
        assertThat(UserProfile.USERNAME_FORMAT.matcher("a".repeat(21)).matches()).isFalse();
        assertThat(UserProfile.USERNAME_FORMAT.matcher("çağrı").matches()).isFalse();
    }

    /** Dosya uzantısı içerik türünden seçilir; GIF'in küçük dosyası yoktur. */
    @Test
    void gorselUzantisiIcerikTurundenSecilir() {
        assertThat(media("image/png").largeFileName()).isEqualTo("anahtar.png");
        assertThat(media("image/jpeg").largeFileName()).isEqualTo("anahtar.jpg");
        assertThat(media("image/gif").largeFileName()).isEqualTo("anahtar.gif");
        assertThat(media("image/gif").smallFileName()).isNull();
    }

    /** Verilen içerik türünde görsel kaydı. */
    private static UserMedia media(String contentType) {
        return UserMedia.create(UUID.randomUUID(), MediaKind.AVATAR,
                new UserMedia.Upload("anahtar", contentType, 1, 1, 1, 1), Instant.EPOCH);
    }
}
