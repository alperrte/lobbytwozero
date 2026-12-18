package com.ltz.hardware.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Karşılaştırma içgörüsü için 2-4 tekil katalog ürünü kimliği.
 * Sınırlar, frontend/src/features/hardware/components/comparison-provider.tsx içindeki
 * MIN_COMPARISON / MAX_COMPARISON değerleriyle aynıdır; biri değişirse diğeri de değişmelidir.
 */
public record CompareProductInsightsRequest(
        @NotNull @Size(min = CompareProductInsightsRequest.MIN_COMPARED_PRODUCTS,
                max = CompareProductInsightsRequest.MAX_COMPARED_PRODUCTS) List<@NotNull UUID> productIds) {
    public static final int MIN_COMPARED_PRODUCTS = 2;
    public static final int MAX_COMPARED_PRODUCTS = 4;
}
