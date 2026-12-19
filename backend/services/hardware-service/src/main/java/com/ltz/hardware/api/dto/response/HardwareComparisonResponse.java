package com.ltz.hardware.api.dto.response;

/** Değerler kayıtlı verilerdir; performans puanı, kazanan veya uyumluluk çıkarımı yoktur. */
public record HardwareComparisonResponse<T>(T left, T right) { }
