package com.ltz.admin.domain.enums;

/**
 * Teslim edilemeyen (FAILED) moderasyon kararının nedeni; {@code moderation_actions.failure_code} kolonunda saklanır.
 * Geçici hatalar (ağ, 5xx, token) deneme hakkı bitene kadar yeniden denenir ve {@link #ATTEMPTS_EXHAUSTED} ile kapanır;
 * hedef servisin kalıcı iş kuralı reddi yeniden denenmeden hemen kapanır.
 */
public enum DeliveryFailure {
    /** Geçici hatalarla deneme hakkı tükendi. */
    ATTEMPTS_EXHAUSTED,
    /** Ürün pasif olduğu için inceleme geri yüklenemez; ürün yeniden etkinleşmeden tekrar denemek sonuç vermez. */
    HARDWARE_PRODUCT_INACTIVE,
    /** Hedef servis kararı tanınmayan bir kalıcı hata koduyla reddetti. */
    TARGET_REJECTED
}
