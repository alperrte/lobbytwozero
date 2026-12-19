package com.ltz.auth.api.dto.request;

import com.ltz.auth.domain.entity.Account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Doğrulama kodunu yeniden gönderme isteği. */
public record ResendEmailVerificationRequest(
        @NotBlank @Email @Size(max = Account.EMAIL_MAX_LENGTH) String email) {

    /** E-posta log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "ResendEmailVerificationRequest[email=***]";
    }
}
