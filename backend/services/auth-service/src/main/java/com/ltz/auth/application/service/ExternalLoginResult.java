package com.ltz.auth.application.service;

/** Harici girişin sonucu: oturum açıldı, 2FA bekleniyor veya ilk girişte (Google/Steam) kullanıcı adı seçilerek kayıt tamamlanmalı. */
public record ExternalLoginResult(Outcome outcome, IssuedSession session, String challengeId, String token) {

    /** Harici girişin hangi aşamada kaldığı. */
    public enum Outcome {
        AUTHENTICATED,
        MFA_REQUIRED,
        MFA_ENROLLMENT_REQUIRED,
        REGISTRATION_REQUIRED,
        GOOGLE_REGISTRATION_REQUIRED,
        EMAIL_VERIFICATION_REQUIRED
    }

    /** Parola girişiyle ortak giriş sonucunu harici giriş sonucuna çevirir. */
    static ExternalLoginResult from(LoginResult login) {
        if (login.requiresEnrollment()) {
            return new ExternalLoginResult(Outcome.MFA_ENROLLMENT_REQUIRED, null, login.challengeId(), null);
        }
        return login.requiresSecondFactor()
                ? new ExternalLoginResult(Outcome.MFA_REQUIRED, null, login.challengeId(), null)
                : new ExternalLoginResult(Outcome.AUTHENTICATED, login.session(), null, null);
    }

    /** İlk Steam girişi: kayıt token'ıyla kullanıcı adı seçilmeli. */
    static ExternalLoginResult registrationRequired(String registrationToken) {
        return new ExternalLoginResult(Outcome.REGISTRATION_REQUIRED, null, null, registrationToken);
    }

    /** İlk kez Google ile gelen kişi: kullanıcı adı seçilene kadar hesap açılmaz; token yalnız kayıt tamamlamak içindir. */
    static ExternalLoginResult googleRegistrationRequired(String registrationToken) {
        return new ExternalLoginResult(Outcome.GOOGLE_REGISTRATION_REQUIRED, null, null, registrationToken);
    }

    /** Hesap e-posta doğrulaması bekliyor; kanıt token'ı doğrulama isteğinde kullanılır. */
    static ExternalLoginResult emailVerificationRequired(String verificationProof) {
        return new ExternalLoginResult(Outcome.EMAIL_VERIFICATION_REQUIRED, null, null, verificationProof);
    }

    /** Challenge ve token log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "ExternalLoginResult[outcome=" + outcome + ", session=" + session
                + ", challengeId=***, token=***]";
    }
}
