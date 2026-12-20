package com.ltz.auth.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.auth.api.dto.request.ConfirmEmailVerificationRequest;
import com.ltz.auth.api.dto.request.ResendEmailVerificationRequest;
import com.ltz.auth.api.dto.response.VerificationPendingResponse;
import com.ltz.auth.application.service.EmailVerificationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Kayıt sonrası e-posta doğrulama uçları (girişsiz); iş kuralları {@link EmailVerificationService} içindedir. */
@RestController
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    /** E-postaya gelen kodu doğrulayıp hesabı kullanılabilir hale getirir. */
    @PostMapping(AuthApiPaths.EMAIL_VERIFICATION_CONFIRM)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody ConfirmEmailVerificationRequest request) {
        emailVerificationService.confirm(request.email(), request.code(), request.password(), request.verificationProof());
    }

    // Hesap olsun olmasın aynı 202 yanıtı döner: bu uçtan hangi e-postaların kayıtlı olduğu öğrenilemez.
    /** Doğrulama kodunu yeniden gönderir; hesap olsun olmasın aynı yanıt döner. */
    @PostMapping(AuthApiPaths.EMAIL_VERIFICATION_RESEND)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public VerificationPendingResponse resend(@Valid @RequestBody ResendEmailVerificationRequest request) {
        emailVerificationService.resend(request.email());
        return VerificationPendingResponse.VERIFY_EMAIL;
    }
}
