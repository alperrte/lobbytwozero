package com.ltz.auth.application.port;

/** Google OIDC: yetkilendirme kodunu (PKCE verifier ile) token'a çevirir ve id_token'ı tam doğrular. */
public interface GoogleOidcPort {

    /** @throws ExternalAuthenticationException token alınamadı veya id_token doğrulanamadı */
    GoogleIdentity authenticate(String code, String codeVerifier, String redirectUri, String expectedNonce);

    /** Google'ın doğruladığı kimlik: sağlayıcıdaki hesap kimliği ve e-posta. */
    record GoogleIdentity(String subject, String email, boolean emailVerified) {

        /** Kimlik ve e-posta log'a düşmesin diye gizlenir. */
        @Override
        public String toString() {
            return "GoogleIdentity[subject=***, email=***, emailVerified=" + emailVerified + "]";
        }
    }
}
