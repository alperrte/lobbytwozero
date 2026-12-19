package com.ltz.hardware.domain.exception;

/** Sürüm veya durum çakışması (ör. eski sürüm, geçersiz durum geçişi); HTTP 409 olarak döner. */
public class HardwareConflictException extends RuntimeException { }
