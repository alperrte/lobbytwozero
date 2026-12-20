package com.ltz.hardware.domain.exception;

/**
 * Pasif ürünün incelemesini geri yükleme isteği (HW-13). Bu kalıcı bir iş kuralı reddidir: aynı karar yeniden
 * denense de sonuç değişmez. Bu yüzden 409 (geçici çakışma) yerine 422 ve {@code HARDWARE_PRODUCT_INACTIVE} kodu
 * ile döner; admin-service kararı yeniden denemeden başarısız sayar ve nedeni admin'e gösterir.
 */
public class HardwareProductInactiveException extends RuntimeException { }
