package com.ltz.auth.api.dto.request;

import com.ltz.auth.domain.entity.Account;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Yeniden doğrulama: parolalı hesapta parola, TOTP etkinse TOTP kodu veya kurtarma kodu (yalnız biri).
 * Parolasız (sosyal) hesapta parola gönderilmez; yakın zamanlı oturum aranır.
 */
public record RequestAccountDeletionRequest(
        @Size(max = Account.PASSWORD_MAX_LENGTH) String password,
        @Pattern(regexp = SecondFactor.TOTP_PATTERN) String code,
        @Size(max = SecondFactor.RECOVERY_CODE_MAX_LENGTH) String recoveryCode) {

    /** TOTP kodu ile kurtarma kodu birlikte gönderilemez. */
    @AssertTrue
    public boolean isAtMostOneSecondFactor() {
        return code == null || recoveryCode == null || recoveryCode.isBlank();
    }

    /** Parola ve kodlar log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "RequestAccountDeletionRequest[password=***, code=***, recoveryCode=***]";
    }
}
