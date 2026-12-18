package com.ltz.hardware.domain.exception;

/** Profilin geçerli senkronizasyon makbuzu sayısı sınıra ulaştı (bkz. HardwareSyncReceiptRepository.MAX_RECEIPTS); HTTP 429. */
public class HardwareSyncCapacityException extends RuntimeException { }
