package com.ltz.hardware.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Katalog ürünü. {@code source} ve {@code reviewSummary} yalnız ilgili uç nokta doldurursa gelir;
 * {@code reviewSummary} boşsa JSON'da yer almaz.
 */
public record HardwareProductResponse(UUID id, ComponentCategory category, String model,
        List<HardwareBrandResponse> brands, SpecificationsResponse specifications, CatalogStatus status, long version,
        HardwareCatalogSourceResponse source,
        @JsonInclude(JsonInclude.Include.NON_NULL) CatalogReviewSummary reviewSummary) {
    /** Katalog ürününün görünür yorum sayısı ve ortalama puanı; yorum yoksa {@link #EMPTY} kullanılır. */
    public record CatalogReviewSummary(long reviewCount, BigDecimal averageRating) {
        public static final CatalogReviewSummary EMPTY = new CatalogReviewSummary(0, null);
    }

    /** Kaynak içeriği ve yorum özeti olmayan temel ürün yanıtı. */
    public HardwareProductResponse(UUID id, ComponentCategory category, String model,
            List<HardwareBrandResponse> brands, SpecificationsResponse specifications, CatalogStatus status, long version) {
        this(id, category, model, brands, specifications, status, version, null, null);
    }

    /** Yorum özetini koruyarak dış kaynak içeriğini ekler. */
    public HardwareProductResponse withSource(HardwareCatalogSourceResponse content) {
        return withCatalogDetails(content, reviewSummary);
    }

    /** Dış kaynak içeriği ve yorum özetiyle ürünün yeni bir kopyasını döndürür. */
    public HardwareProductResponse withCatalogDetails(HardwareCatalogSourceResponse content, CatalogReviewSummary summary) {
        return new HardwareProductResponse(id, category, model, brands, specifications, status, version, content, summary);
    }
}
