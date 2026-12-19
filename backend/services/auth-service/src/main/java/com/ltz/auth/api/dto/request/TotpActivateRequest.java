package com.ltz.auth.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Girişliyken 2FA açarken doğrulayıcı uygulamadaki ilk kod. */
public record TotpActivateRequest(@NotNull @Pattern(regexp = SecondFactor.TOTP_PATTERN) String code) {

    /** Kod log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "TotpActivateRequest[code=***]";
    }
}
