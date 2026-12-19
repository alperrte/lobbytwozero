package com.ltz.auth.api.dto.request;

/** Yönetici işlemlerindeki gerekçe alanının ortak üst sınırı (denetim tablosu sütunuyla aynı). */
final class AdminReason {

    static final int MAX_LENGTH = 500;

    /** Yalnız sabit tutar; nesnesi oluşturulmaz. */
    private AdminReason() {
    }
}
