package com.ltz.hardware.domain.exception;

/** Moderasyon outbox'ında bekleyen olay sınırı doldu, olay kuyruğa alınamadı; HTTP 503. */
public class HardwareDeliveryUnavailableException extends RuntimeException { }
