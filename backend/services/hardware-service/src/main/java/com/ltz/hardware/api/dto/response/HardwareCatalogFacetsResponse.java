package com.ltz.hardware.api.dto.response;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.List;
import java.util.Map;

/** Bir kategori için kayıtlı ayrık filtre değerleri; {@code facets} anahtarları katalog filtre parametre adlarıdır. */
public record HardwareCatalogFacetsResponse(ComponentCategory category, Map<String, List<Option>> facets) {
    /** {@code value} filtre parametresinin beklediği değerdir; {@code label} gösterim metnidir. */
    public record Option(String value, String label, long count) { }
}
