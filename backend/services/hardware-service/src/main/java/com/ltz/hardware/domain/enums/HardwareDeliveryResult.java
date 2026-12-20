package com.ltz.hardware.domain.enums;

/**
 * Bir outbox teslim denemesinin sonucu: DELIVERED alıcı kabul etti; IGNORED alıcı kalıcı olarak yok saydı;
 * REJECTED istek kalıcı olarak geçersiz; RETRY geçici hata (deneme sayılır); DEFERRED servis token'ı
 * alınamadı (deneme sayılmaz).
 */
public enum HardwareDeliveryResult { DELIVERED, IGNORED, REJECTED, RETRY, DEFERRED }
