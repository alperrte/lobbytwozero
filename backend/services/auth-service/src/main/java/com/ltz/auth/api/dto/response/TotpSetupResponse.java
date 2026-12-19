package com.ltz.auth.api.dto.response;

/** Doğrulayıcı uygulamaya eklenecek gizli anahtar ve QR adresi; yalnız kurulum sırasında döner. */
public record TotpSetupResponse(String secret, String otpauthUri) {

    /** Gizli anahtar log'a düşmesin diye gizlenir. */
    @Override
    public String toString() {
        return "TotpSetupResponse[secret=***, otpauthUri=***]";
    }
}
