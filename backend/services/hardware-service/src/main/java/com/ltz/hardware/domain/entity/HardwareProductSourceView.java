package com.ltz.hardware.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * {@code hardware_product_sources} tablosunun salt okunur görünümü. Yalnız katalog aramasının
 * ihtiyaç duyduğu kolonlar eşlenir; satırları yalnız {@code HardwareCatalogSourceRepository} ve
 * PC part içe aktarıcısı yazar.
 */
@Entity
@Immutable
@Table(name = "hardware_product_sources")
public class HardwareProductSourceView {
    @Id private UUID id;
    @Column(name = "product_id") private UUID productId;
    /** Kaynak kalitesi (ör. VERIFIED); yalnız doğrulanmış kaynaklar karşılaştırmada kullanılır. */
    @Column(nullable = false, length = 32) private String quality;
    /**
     * JSONB kolonu: tipli değer anahtarından {@link HardwareCatalogContent.Value} biçimindeki
     * ({@code number}, {@code text}, {@code unit}, {@code featureId}) nesneye eşleme; entity'de ham JSON
     * metni olarak tutulur.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "typed_specs", nullable = false)
    private String typedSpecs;

    protected HardwareProductSourceView() { }
}
