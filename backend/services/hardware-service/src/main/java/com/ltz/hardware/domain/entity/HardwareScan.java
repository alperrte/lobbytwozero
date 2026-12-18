package com.ltz.hardware.domain.entity;

import com.ltz.hardware.domain.enums.ComponentCategory;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Masaüstü uygulamasından gelen doğrulanmış donanım tarifi; cihazın fiziksel olarak gerçek
 * olduğunun kanıtı değildir. Şema sürümü {@value #SCHEMA_VERSION}, en çok {@value #MAX_COMPONENTS}
 * bileşen, bileşen anahtarları benzersizdir. Bileşenler {@code componentKey} sırasına dizilir
 * (parmak izi girdi sırasından bağımsız olur) ve {@code capturedAt} mikrosaniyeye kırpılır
 * (PostgreSQL {@code timestamptz} hassasiyetiyle aynı).
 */
public record HardwareScan(int schemaVersion, Instant capturedAt, List<Component> components) {
    /** Desteklenen tarama şema sürümü; DTO schemaVersion {@code @Min}/{@code @Max} değeriyle aynıdır. */
    public static final int SCHEMA_VERSION = 1;
    /** Bir taramadaki en çok bileşen; DTO components {@code @Size(max)} değeriyle aynıdır. */
    public static final int MAX_COMPONENTS = 32;
    /** Tarama zamanı geçmişte en çok bu kadar eski olabilir. */
    private static final Duration MAX_AGE = Duration.ofHours(24);
    /** İstemci saat farkı için gelecekte izin verilen pay. */
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    public HardwareScan {
        if (schemaVersion != SCHEMA_VERSION || capturedAt == null || components == null || components.isEmpty()
                || components.size() > MAX_COMPONENTS || components.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Geçersiz tarama");
        }
        components = components.stream().sorted(Comparator.comparing(Component::componentKey)).toList();
        if (components.stream().map(Component::componentKey).distinct().count() != components.size()) {
            throw new IllegalArgumentException("Tekrarlanan bileşen anahtarı");
        }
        capturedAt = capturedAt.truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Tarama zamanı geçmişte en çok 24 saat, gelecekte en çok 5 dakika (saat farkı payı) olabilir;
     * aksi hâlde IllegalArgumentException fırlatılır. Kurucudan ayrıdır, çünkü geçerli "şimdi"
     * çağıran tarafından verilir.
     */
    public void validateTime(Instant now) {
        if (capturedAt.isBefore(now.minus(MAX_AGE))
                || capturedAt.isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw new IllegalArgumentException("Geçersiz tarama zamanı");
        }
    }

    /**
     * Taranan tek parça. Metinler CatalogText ile temizlenir; spesifikasyon metinleri
     * {@value HardwareSpecifications#TEXT_MAX_LENGTH} karakterle sınırlıdır. {@code componentKey}
     * aynı cihazdaki parçayı taramalar arasında eşleştirir.
     */
    public record Component(UUID componentKey, ComponentCategory category, String modelName,
            String brandName, int quantity, HardwareSpecifications specifications) {
        public Component {
            if (componentKey == null || category == null || quantity < HardwareComponent.MIN_QUANTITY
                    || quantity > HardwareComponent.MAX_QUANTITY) {
                throw new IllegalArgumentException("Geçersiz tarama bileşeni");
            }
            modelName = CatalogText.clean(modelName, HardwareComponent.MODEL_NAME_MAX_LENGTH);
            brandName = brandName == null ? null : CatalogText.clean(brandName, HardwareComponent.BRAND_NAME_MAX_LENGTH);
            if (specifications != null) {
                specifications = new HardwareSpecifications(new HardwareSpecifications.Values(
                        specifications.getCapacityGb(), specifications.getClockMhz(), specifications.getCoreCount(),
                        specifications.getPowerWatts(), text(specifications.getMemoryType()), text(specifications.getSocket()),
                        text(specifications.getInterfaceType()), text(specifications.getFormFactor())));
            }
        }

        private static String text(String value) {
            return value == null ? null : CatalogText.clean(value, HardwareSpecifications.TEXT_MAX_LENGTH);
        }

        /** Taramadan, katalog ürünü/markası bağlanmamış (null) bir bileşen seçimi üretir. */
        public HardwareComponent.Selection selection() {
            return new HardwareComponent.Selection(category, null, null, modelName, brandName, specifications);
        }
    }
}
