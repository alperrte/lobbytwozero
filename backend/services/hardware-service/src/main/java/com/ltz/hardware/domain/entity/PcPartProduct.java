package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.Map;

/**
 * PC parça veri setinden gelen tek satırın doğrulanmış hâli. Yalnız izin listesindeki
 * teknik alanlar saklanır veya raporlanır; {@code contentHash} değişiklik tespiti içindir.
 */
public record PcPartProduct(ComponentCategory category, String name, String model, String brand,
        String identity, String contentHash, HardwareSpecifications specifications, Map<String, Value> technical) {
}
