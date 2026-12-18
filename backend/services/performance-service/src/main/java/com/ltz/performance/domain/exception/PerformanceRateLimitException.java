package com.ltz.performance.domain.exception;

/**
 * Yazma sınırı aşıldı (HTTP 429); sunucu yeniden deneme süresini {@code Retry-After} ile bildirir.
 */
public class PerformanceRateLimitException extends RuntimeException { }
