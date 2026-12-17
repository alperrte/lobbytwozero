package com.ltz.hardware.domain.exception;

/** Hız/kota sınırı aşıldı; HTTP 429 ve Retry-After ile döner. */
public class HardwareRateLimitException extends RuntimeException { }
