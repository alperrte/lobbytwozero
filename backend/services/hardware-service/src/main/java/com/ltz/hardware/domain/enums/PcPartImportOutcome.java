package com.ltz.hardware.domain.enums;

/**
  * Tek bir PC parça satırının içe aktarma sonucu: ADDED yeni ürün, UPDATED içerik değişti,
  * UNCHANGED aynı içerik,
  * SKIPPED mevcut ürün aktif değil ya da veri setinin sahibi değil (elle yönetilen ürüne
  * dokunulmaz).
 */
public enum PcPartImportOutcome { ADDED, UPDATED, UNCHANGED, SKIPPED }
