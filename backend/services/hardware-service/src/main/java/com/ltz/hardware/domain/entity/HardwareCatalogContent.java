package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Doğrulanmış katalog içeriği; ham sağlayıcı yanıtı ya da kullanıcı yorumu taşımaz.
 *
 * @param externalId sağlayıcıdaki ürün kimliği ({@code hardware_product_sources.external_product_id})
 * @param gtins ürünün barkod (GTIN/EAN) numaraları
 * @param specifications standart (tipli olmayan) teknik değerler
 * @param typedSpecs karşılaştırma için anahtar bazında tipli (sayı/metin + birim) değerler;
 *                   {@code hardware_product_sources.typed_specs} JSONB kolonuna yazılır
 * @param featureGroups sağlayıcının gruplanmış, insan okunur özellik listesi (ürün sayfasında gösterilir)
 * @param contentHash içerik değişikliğini tespit etmek için sağlayıcı verisinin SHA-256 özeti (hex)
 */
public record HardwareCatalogContent(String externalId, ComponentCategory category, String model, String brand,
        String mpn, List<String> gtins, String locale, Instant updatedAt, HardwareSpecifications specifications,
        Map<String, Value> typedSpecs, List<Group> featureGroups, List<Asset> assets, String contentHash) {
    /**
     * Tipli spesifikasyon değeri: sayısal ya da metin, isteğe bağlı birim ve sağlayıcı
     * featureId'si.
     */
    public record Value(BigDecimal number, String text, String unit, String featureId) { }

    /** Sağlayıcının tek bir özelliği (ör. "Önbellek: 32 MB"); tipli değerlerden bağımsız, gösterim içindir. */
    public record Feature(String id, String name, String value, String unit) { }

    /** Sağlayıcının özellikleri başlık altında topladığı grup (ör. "Bellek"). */
    public record Group(String name, List<Feature> features) { }

    /** Ürün görseli; {@code primary} ana görseli işaretler, indirme adresi {@link #toString()} çıktısında gizlenir. */
    public record Asset(String id, URI download, String alt, boolean primary) {
        /** İndirme adresi log ve hata çıktısına sızmasın diye gizlenir. */
        @Override public String toString() { return "Asset[id=" + id + ", download=REDACTED]"; }
    }
}
