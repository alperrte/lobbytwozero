package com.ltz.auth.api.dto.request;

import com.ltz.auth.domain.entity.Account;
import com.ltz.auth.domain.entity.EmailVerificationCode;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** E-posta doğrulama isteği. {@code toString} maskelenir: kod, parola ve kanıt loglara düşmez. */
public record ConfirmEmailVerificationRequest(
        @NotBlank @Email @Size(max = Account.EMAIL_MAX_LENGTH) String email,
        @NotNull @Pattern(regexp = EmailVerificationCode.CODE_PATTERN) String code,
        @Size(max = Account.PASSWORD_MAX_LENGTH) String password,
        @Size(max = SecondFactor.OPAQUE_TOKEN_MAX_LENGTH) String verificationProof) {

    /** E-posta, kod, parola ve kanıt log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "ConfirmEmailVerificationRequest[email=***, code=***, password=***, verificationProof=***]";
    }
}
