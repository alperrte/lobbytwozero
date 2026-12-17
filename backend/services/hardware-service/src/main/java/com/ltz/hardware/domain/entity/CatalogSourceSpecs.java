package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import java.util.Map;

/** Bir ürünün DOĞRULANMIŞ (VERIFIED) tek bir kaynağının sağlayıcısı ve tipli teknik değerleri. */
public record CatalogSourceSpecs(String provider, Map<String, Value> typedSpecs) { }
