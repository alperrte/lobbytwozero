package com.ltz.auth.api.dto.request;

import com.ltz.auth.domain.entity.Account;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Harici kimlik bağlama/kaldırma için yeniden doğrulama: mevcut parola; TOTP etkinse TOTP kodu veya kurtarma kodu
 * (yalnız biri). Cihaz bağlama ve e-posta değiştirmeyle aynı kural.
 */
public record ExternalIdentityReauthRequest(
        @NotNull @Size(max = Account.PASSWORD_MAX_LENGTH) String password,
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
        return "ExternalIdentityReauthRequest[password=***, code=***, recoveryCode=***]";
    }
}
