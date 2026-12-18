package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.UUID;

/** Karşılaştırmada bileşen/ürün özeti; katalog ürününde {@code quantity} null'dır. */
public record HardwareTechnicalComparisonItem(UUID id, ComponentCategory category,
        String modelName, Integer quantity, SpecificationsResponse specifications) { }
