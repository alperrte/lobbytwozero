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
 * olduğunun kanıtı değildir. Şema sürümü 1, en çok 32 bileşen, bileşen anahtarları benzersizdir.
 */
public record HardwareScan(int schemaVersion, Instant capturedAt, List<Component> components) {
    public static final int MAX_COMPONENTS = 32;
    /** Tarama zamanı geçmişte en çok bu kadar eski olabilir. */
    private static final Duration MAX_AGE = Duration.ofHours(24);
    /** İstemci saat farkı için gelecekte izin verilen pay. */
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    public HardwareScan {
        if (schemaVersion != 1 || capturedAt == null || components == null || components.isEmpty()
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
     * Tarama zamanı geçmişte en çok 24 saat, gelecekte en çok 5 dakika (saat farkı payı) olabilir.
     */
    public void validateTime(Instant now) {
        if (capturedAt.isBefore(now.minus(MAX_AGE))
                || capturedAt.isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw new IllegalArgumentException("Geçersiz tarama zamanı");
        }
    }

    /**
     * Taranan tek parça. Metinler CatalogText ile temizlenir; spesifikasyon metinleri 32 karakterle
     * sınırlıdır. {@code componentKey} aynı cihazdaki parçayı taramalar arasında eşleştirir.
     */
    public record Component(UUID componentKey, ComponentCategory category, String modelName,
            String brandName, int quantity, HardwareSpecifications specifications) {
        public Component {
            if (componentKey == null || category == null || quantity < 1 || quantity > HardwareComponent.MAX_QUANTITY) {
                throw new IllegalArgumentException("Geçersiz tarama bileşeni");
            }
            modelName = CatalogText.clean(modelName, 160);
            brandName = brandName == null ? null : CatalogText.clean(brandName, 100);
            if (specifications != null) {
                specifications = new HardwareSpecifications(new HardwareSpecifications.Values(
                        specifications.getCapacityGb(), specifications.getClockMhz(), specifications.getCoreCount(),
                        specifications.getPowerWatts(), text(specifications.getMemoryType()), text(specifications.getSocket()),
                        text(specifications.getInterfaceType()), text(specifications.getFormFactor())));
            }
        }

        private static String text(String value) { return value == null ? null : CatalogText.clean(value, 32); }

        public HardwareComponent.Selection selection() {
            return new HardwareComponent.Selection(category, null, null, modelName, brandName, specifications);
        }
    }
}
