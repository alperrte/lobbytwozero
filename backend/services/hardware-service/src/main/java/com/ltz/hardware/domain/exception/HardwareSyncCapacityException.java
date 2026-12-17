package com.ltz.hardware.domain.exception;

/** Profilin geçerli senkronizasyon makbuzu sayısı sınıra (500) ulaştı; HTTP 429. */
public class HardwareSyncCapacityException extends RuntimeException { }
