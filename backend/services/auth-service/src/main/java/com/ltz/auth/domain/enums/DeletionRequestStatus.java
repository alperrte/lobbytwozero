package com.ltz.auth.domain.enums;

/** Hesap silme talebinin durumu; COORDINATING iken servislerin silme onayı beklenir. */
public enum DeletionRequestStatus {
    COORDINATING,
    COMPLETED,
    /** Bekleme süresi içinde kullanıcı vazgeçti; görevler silindi, hesap yeniden ACTIVE. */
    CANCELLED
}
