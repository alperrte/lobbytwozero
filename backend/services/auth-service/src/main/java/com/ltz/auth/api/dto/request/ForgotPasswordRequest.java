package com.ltz.auth.api.dto.request;

import com.ltz.auth.domain.entity.Account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Parola sıfırlama bağlantısı isteği; e-posta kişisel veri olduğu için {@code toString} maskelenir. */
public record ForgotPasswordRequest(@NotBlank @Email @Size(max = Account.EMAIL_MAX_LENGTH) String email) {

    /** E-posta log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "ForgotPasswordRequest[email=***]";
    }
}
