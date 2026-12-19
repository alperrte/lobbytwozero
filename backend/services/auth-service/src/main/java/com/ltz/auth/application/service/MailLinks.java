package com.ltz.auth.application.service;

/** E-postayla gönderilen tek kullanımlık bağlantıların ortak biçimi (parola sıfırlama, hesap silme onayı). */
final class MailLinks {

    // Token "?" yerine "#" sonrasına konur: tarayıcı bu kısmı sunucuya göndermez, erişim loglarına ve Referer'a düşmez.
    static final String TOKEN_FRAGMENT = "#token=";

    /** Yalnız sabit tutar; nesnesi oluşturulmaz. */
    private MailLinks() {
    }
}
