package com.ltz.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.ltz.auth.domain.enums.RoleCode;

/** Tek yerde toplanan sabitlerin değerini sabitler: biri yanlışlıkla değişirse bağlantı ya da hata eşlemesi bozulur. */
class SharedConstantsTest {

    @Test
    void tokenBaglantininSunucuyaGitmeyenKismindaTasinir() {
        assertThat(MailLinks.TOKEN_FRAGMENT).isEqualTo("#token=");
    }

    @Test
    void benzersizlikKisitiAdlariMigrationIleAyniKalir() {
        assertThat(RegistrationService.USERNAME_UNIQUE_CONSTRAINT).isEqualTo("uq_accounts_username_normalized");
        assertThat(RegistrationService.EMAIL_UNIQUE_CONSTRAINT).isEqualTo("uq_accounts_email_normalized");
    }

    @Test
    void eksikRolMesajiHangiRolunBulunamadiginiSoyler() {
        assertThat(RegistrationService.missingRoleSeed(RoleCode.PLAYER)).isEqualTo("Initial role seed is missing: PLAYER");
    }
}
