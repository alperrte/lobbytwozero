package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.ComponentCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

/**
 * Profildeki tek bir donanım parçası ({@code hardware_profile_components} tablosu).
 * {@code source} {@link #SOURCE_MANUAL} (kullanıcı girişi) ya da {@link #SOURCE_DESKTOP_SYNC}
 * (masaüstü taramasından gelen, {@code syncComponentKey} ile eşleşen) olur.
 * Adet {@value #MIN_QUANTITY}-{@value #MAX_QUANTITY} arasındadır; marka seçilmişse ürün de
 * seçilmiş olmalıdır. İyimser kilitleme {@code version} ile yapılır.
 */
@Entity
@Table(name = "hardware_profile_components")
@Getter
public class HardwareComponent {
    /** Tek satırdaki en az adet; DTO quantity {@code @Min} değeriyle aynıdır. */
    public static final int MIN_QUANTITY = 1;
    /** Tek satırdaki en çok adet; DTO quantity {@code @Max} değeriyle aynıdır. */
    public static final int MAX_QUANTITY = 128;
    /** Model adı üst sınırı; {@code model_name} kolonu ve DTO modelName alanlarıyla aynıdır. */
    public static final int MODEL_NAME_MAX_LENGTH = 160;
    /** Marka adı üst sınırı; {@code brand_name} kolonu ve DTO brandName alanlarıyla aynıdır. */
    public static final int BRAND_NAME_MAX_LENGTH = 100;
    /** {@code source} değeri: kullanıcının elle girdiği parça. */
    public static final String SOURCE_MANUAL = "MANUAL";
    /** {@code source} değeri: masaüstü taramasından senkronize edilen parça. */
    public static final String SOURCE_DESKTOP_SYNC = "DESKTOP_SYNC";

    @Id private UUID id;
    @Column(name = "profile_id", nullable = false, updatable = false) private UUID profileId;
    @Column(name = "product_id") private UUID productId;
    @Column(name = "brand_id") private UUID brandId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32) private ComponentCategory category;
    @Column(name = "model_name", nullable = false, length = MODEL_NAME_MAX_LENGTH) private String modelName;
    @Column(name = "brand_name", length = BRAND_NAME_MAX_LENGTH) private String brandName;
    @Column(nullable = false) private int quantity;
    @Embedded private HardwareSpecifications specifications;
    @Column(nullable = false, length = 32) private String source;
    @Column(name = "sync_component_key") private UUID syncComponentKey;
    @Version private long version;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected HardwareComponent() { }

    /**
     * Parçanın kullanıcı/tarama tarafından seçilen alanları; {@code productId} ve {@code brandId}
     * katalogdan seçim yapılmadıysa null'dır.
     */
    public record Selection(ComponentCategory category, UUID productId, UUID brandId,
                            String modelName, String brandName, HardwareSpecifications specifications) { }

    /** Elle girilmiş ({@link #SOURCE_MANUAL}) parça üretir; adet ve ürün/marka tutarlılığı burada doğrulanır. */
    public HardwareComponent(UUID profileId, Selection selection, int quantity) {
        this.id = UUID.randomUUID();
        this.profileId = Objects.requireNonNull(profileId);
        this.category = Objects.requireNonNull(selection.category());
        this.productId = selection.productId();
        this.brandId = selection.brandId();
        this.modelName = name(selection.modelName(), MODEL_NAME_MAX_LENGTH, true);
        this.brandName = name(selection.brandName(), BRAND_NAME_MAX_LENGTH, false);
        if (quantity < MIN_QUANTITY || quantity > MAX_QUANTITY || (brandId != null && productId == null)) {
            throw new IllegalArgumentException("Geçersiz bileşen");
        }
        this.quantity = quantity;
        this.specifications = selection.specifications();
        this.source = SOURCE_MANUAL;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    /** Ad metnini doğrular ve kırpar; zorunlu değilse null geçerlidir, verilmişse boş olamaz. */
    private static String name(String value, int max, boolean required) {
        if (!required && value == null) return null;
        if (value == null || value.isBlank() || value.length() > max
                || value.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException("Geçersiz bileşen adı");
        }
        return value.strip();
    }

    /**
     * Elle düzenleme: kaynağı {@link #SOURCE_MANUAL} yapar ve senkronizasyon anahtarını siler, böylece sonraki
     * taramalar bu satırın üzerine yazmaz.
     */
    public void replaceWith(HardwareComponent replacement) {
        copyDetails(replacement);
        source = SOURCE_MANUAL;
        syncComponentKey = null;
    }

    /** Masaüstü taramasından bileşen üretir; tarama anahtarı eşleştirme için saklanır. */
    public static HardwareComponent desktop(UUID profileId, HardwareScan.Component scanned) {
        var component = new HardwareComponent(profileId, scanned.selection(), scanned.quantity());
        component.source = SOURCE_DESKTOP_SYNC;
        component.syncComponentKey = scanned.componentKey();
        return component;
    }

    /**
     * Yalnız aynı senkronizasyon anahtarına sahip {@link #SOURCE_DESKTOP_SYNC} satırı tarama
     * değeriyle güncellenir; elle düzenlenmiş (MANUAL) satırın üzerine yazılmaz.
     */
    public void replaceFromScan(HardwareScan.Component scanned) {
        if (!SOURCE_DESKTOP_SYNC.equals(source) || !Objects.equals(syncComponentKey, scanned.componentKey())) {
            throw new IllegalArgumentException("Senkronizasyon anahtarı uyuşmuyor");
        }
        copyDetails(desktop(profileId, scanned));
    }

    /**
     * Aynı profile ait bileşenin alanlarını kopyalar; kimlik, kaynak ve anahtar alanlarına dokunmaz.
     * {@code updatedAt} {@link UpdateInstant#next} ile kesin artan tutulur (saat ilerlemediyse
     * önceki değere 1 mikrosaniye eklenir).
     */
    private void copyDetails(HardwareComponent replacement) {
        if (!profileId.equals(replacement.profileId)) throw new IllegalArgumentException("Profil uyuşmuyor");
        this.category = replacement.category;
        this.productId = replacement.productId;
        this.brandId = replacement.brandId;
        this.modelName = replacement.modelName;
        this.brandName = replacement.brandName;
        this.quantity = replacement.quantity;
        this.specifications = replacement.specifications;
        this.updatedAt = UpdateInstant.next(updatedAt);
    }
}
