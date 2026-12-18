package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.util.Map;

/**
 * PC parça veri setinden gelen tek satırın doğrulanmış hâli. Yalnız izin listesindeki
 * teknik alanlar saklanır veya raporlanır.
 *
 * @param identity kategori, normalleştirilmiş ad ve teknik içerikten türetilen SHA-256 özeti; içe aktarılan
 *                 satırın kaynak ürün kaydıyla eşleştirme anahtarıdır
 * @param contentHash ad ve teknik içeriğin SHA-256 özeti; yeniden içe aktarmada değişiklik tespiti içindir
 * @param technical izin listesindeki tipli teknik değerler (karşılaştırma ölçütleri bunları okur)
 */
public record PcPartProduct(ComponentCategory category, String name, String model, String brand,
        String identity, String contentHash, HardwareSpecifications specifications, Map<String, Value> technical) {
}
