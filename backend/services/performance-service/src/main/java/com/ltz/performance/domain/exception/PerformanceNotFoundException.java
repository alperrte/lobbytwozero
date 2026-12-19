package com.ltz.performance.domain.exception;

/**
 * Kayıt yok ya da çağıranın değil (HTTP 404). İkisi bilerek ayırt edilmez: aksi halde kimlik tahmini ile başkasının
 * kaydının varlığı sızdırılır (IDOR).
 */
public class PerformanceNotFoundException extends RuntimeException { }
