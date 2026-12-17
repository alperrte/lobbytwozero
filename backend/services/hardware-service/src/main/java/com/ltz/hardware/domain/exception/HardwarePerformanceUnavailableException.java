package com.ltz.hardware.domain.exception;

/** performance-service özeti alınamadı (erişilemiyor veya geçersiz yanıt); HTTP 503. */
public class HardwarePerformanceUnavailableException extends RuntimeException {
    public HardwarePerformanceUnavailableException() { super("Performance summary unavailable"); }
}
