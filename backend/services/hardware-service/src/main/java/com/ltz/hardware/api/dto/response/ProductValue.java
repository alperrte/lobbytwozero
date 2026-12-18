package com.ltz.hardware.api.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Bir ürünün bir ölçütteki güvenilir değeri. Sayısal ölçütte {@code number} (kanonik birimde), eşleşme
 * ölçütlerinde {@code text} dolar. Değer eksik, güvenilmez veya kaynaklar çelişkiliyse ikisi de null'dır.
 */
public record ProductValue(UUID productId, BigDecimal number, String text) { }
