package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.ComponentCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.Collections;
import java.util.Objects;
import java.time.Instant;
import com.ltz.hardware.domain.enums.CatalogStatus;
import com.ltz.hardware.domain.exception.HardwareConflictException;
import lombok.Getter;

/**
 * Genel donanım modeli ({@code hardware_products} tablosu); isteğe bağlı üreticilerden
 * (markalardan) bağımsız vardır. {@code (category, normalized_model, catalog_variant)} birlikte
 * benzersizdir. İyimser kilitleme {@code version} ile yapılır.
 */
@Entity
@Table(name = "hardware_products")
@Getter
public class HardwareProduct {
    /** Bir ürüne bağlanabilecek en çok marka; DTO brandIds {@code @Size(max)} değeriyle aynıdır. */
    public static final int MAX_BRANDS = 100;
    /** Model adı üst sınırı; {@code model} ve {@code normalized_model} kolonları ve DTO model alanıyla aynıdır. */
    public static final int MODEL_MAX_LENGTH = 160;
    /**
     * Sağlayıcı ürün kimliği üst sınırı. {@code catalog_variant} kolonuna (128) kaynak öneki
     * {@code OPEN_ICECAT:} ile birlikte sığar.
     */
    private static final int EXTERNAL_ID_MAX_LENGTH = 64;

    @Id private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ComponentCategory category;
    @Column(nullable = false, length = MODEL_MAX_LENGTH)
    private String model;
    @Column(name = "normalized_model", nullable = false, length = MODEL_MAX_LENGTH)
    private String normalizedModel;
    /**
     * Boş: elle girilmiş genel model. İçe aktarılanlarda {@code OPEN_ICECAT:<externalId>} biçimindedir;
     * böylece aynı model adını taşıyan farklı kaynak kayıtları {@code (category, normalized_model,
     * catalog_variant)} benzersizlik kısıtına takılmaz.
     */
    @Column(name = "catalog_variant", nullable = false, length = 128)
    private String catalogVariant = "";
    @Column(name = "catalog_published", nullable = false)
    private boolean catalogPublished = true;
    @Embedded private HardwareSpecifications specifications;
    @Version private Long version;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CatalogStatus status;
    @ManyToMany
    @JoinTable(name = "hardware_product_brands", joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "brand_id"))
    private Set<HardwareBrand> brands = new HashSet<>();
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    protected HardwareProduct() { }

    public HardwareProduct(ComponentCategory category, String model, HardwareSpecifications specifications,
                           Set<HardwareBrand> brands) {
        id = UUID.randomUUID();
        this.category = Objects.requireNonNull(category);
        status = CatalogStatus.ACTIVE;
        createdAt = Instant.now();
        update(model, specifications, brands);
    }

    public Set<HardwareBrand> getBrands() { return Collections.unmodifiableSet(brands); }

    /**
     * İçe aktarılmış ürünü kataloğa görünür yapar ({@code catalog_published = true}). Kaynak
     * kalitesi bozulduğunda yayın SQL ile kapatılır (HardwareCatalogSourceRepository#mark);
     * bu metod yayını yeniden açar.
     */
    public void publishImported() { catalogPublished = true; }

    /**
     * Icecat içe aktarma boru hattının üreteceği ürün. Şu an main kodunda bunu çağıran bir
     * içe aktarıcı yoktur.
     */
    public static HardwareProduct imported(ComponentCategory category, String model, HardwareSpecifications specifications,
            Set<HardwareBrand> brands, String externalId) {
        var product = new HardwareProduct(category, model, specifications, brands);
        product.catalogVariant = "OPEN_ICECAT:" + CatalogText.clean(externalId, EXTERNAL_ID_MAX_LENGTH);
        return product;
    }

    /**
     * İstemcinin gördüğü sürüm güncel değilse (iyimser kilitleme) HardwareConflictException
     * fırlatır.
     */
    public void requireVersion(long expected) {
        if (version == null || version != expected) throw new HardwareConflictException();
    }

    /** Ürün ACTIVE değilse (arşivlenmişse) HardwareConflictException fırlatır. */
    public void requireActive() {
        if (status != CatalogStatus.ACTIVE) throw new HardwareConflictException();
    }

    /**
     * Model adı, teknik değerler ve marka kümesini değiştirir; yalnız ACTIVE ürün ve ACTIVE
     * markalarla (en çok {@value #MAX_BRANDS}) çalışır. Marka kümesi verilenle değiştirilir.
     */
    public void update(String model, HardwareSpecifications specifications, Set<HardwareBrand> brands) {
        requireActive();
        if (brands == null || brands.size() > MAX_BRANDS) throw new IllegalArgumentException("Geçersiz marka seçenekleri");
        brands.forEach(HardwareBrand::requireActive);
        this.model = CatalogText.clean(model, MODEL_MAX_LENGTH);
        normalizedModel = CatalogText.normalize(model, MODEL_MAX_LENGTH);
        this.specifications = specifications;
        this.brands.clear();
        this.brands.addAll(brands);
        touch();
    }

    /** ACTIVE ürünü ARCHIVED yapar; arşivlenmiş ürün güncellenemez. */
    public void archive() {
        requireActive();
        status = CatalogStatus.ARCHIVED;
        touch();
    }

    /** updatedAt her zaman öncekinden büyük kalır; saat ilerlemediyse 1 mikrosaniye eklenir. */
    private void touch() {
        updatedAt = UpdateInstant.next(updatedAt);
    }
}
