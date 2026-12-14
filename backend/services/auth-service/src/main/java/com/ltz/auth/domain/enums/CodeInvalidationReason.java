package com.ltz.auth.domain.enums;

/** Kullanılmamış bir kodun/token'ın neden geçersiz kılındığı: yerine yenisi üretildi ya da e-postası gönderilemedi. */
public enum CodeInvalidationReason {
    SUPERSEDED,
    DELIVERY_FAILED
}
