package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.ComparisonProvider;

/**
 * Bir karşılaştırma ölçütünün bir sağlayıcıdaki tipli spesifikasyon anahtarı.
 *
 * @param featureId boş değilse yalnız bu featureId ile gelen değer güvenilir sayılır
 * @param unit boş değilse kaynağın etiketine bakılmaksızın değerin gerçek birimi (ör. PC_PART RAM hızı MT/s'dir)
 */
public record ComparisonSourceKey(ComparisonProvider provider, String key, String featureId, String unit) {
    /** Ek doğrulaması olmayan (featureId ve birim zorunluluğu bulunmayan) PC_PART anahtarı. */
    public static ComparisonSourceKey pcPart(String key) {
        return new ComparisonSourceKey(ComparisonProvider.PC_PART_DATASET, key, null, null);
    }

    /** Birim ve featureId doğrulaması gereken PC_PART ölçütleri için anahtar üretir. */
    public static ComparisonSourceKey pcPart(String key, String featureId, String unit) {
        return new ComparisonSourceKey(ComparisonProvider.PC_PART_DATASET, key, featureId, unit);
    }

    /** Open Icecat tipli spesifikasyon anahtarı (featureId ve birim doğrulaması yoktur). */
    public static ComparisonSourceKey icecat(String key) {
        return new ComparisonSourceKey(ComparisonProvider.OPEN_ICECAT, key, null, null);
    }

    /** {@code hardware_product_sources.source_provider} değeri bu anahtarın sağlayıcısına aitse true. */
    public boolean matches(String sourceProvider) {
        return provider.name().equals(sourceProvider);
    }
}
