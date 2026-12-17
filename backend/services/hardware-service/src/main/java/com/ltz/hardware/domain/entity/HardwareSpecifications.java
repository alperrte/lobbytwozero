package com.ltz.hardware.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Bileşen/ürün teknik değerleri. Sayısal alanlar pozitif ve üst sınırlıdır (kapasite en çok
 * 1048576 GB, saat 20000 MHz, çekirdek 1024, güç 10000 W); metinler en çok 32 karakterdir,
 * {@code <}, {@code >} ve kontrol karakteri içeremez. null değer "bilinmiyor" demektir.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HardwareSpecifications {
    @Column(name = "capacity_gb")
    private Integer capacityGb;
    @Column(name = "clock_mhz")
    private Integer clockMhz;
    @Column(name = "core_count")
    private Integer coreCount;
    @Column(name = "power_watts")
    private Integer powerWatts;
    @Column(name = "memory_type", length = 32)
    private String memoryType;
    @Column(length = 32)
    private String socket;
    @Column(name = "interface_type", length = 32)
    private String interfaceType;
    @Column(name = "form_factor", length = 32)
    private String formFactor;

    public record Values(Integer capacityGb, Integer clockMhz, Integer coreCount, Integer powerWatts,
                         String memoryType, String socket, String interfaceType, String formFactor) { }

    public HardwareSpecifications(Values values) {
        this.capacityGb = range(values.capacityGb(), 1048576);
        this.clockMhz = range(values.clockMhz(), 20000);
        this.coreCount = range(values.coreCount(), 1024);
        this.powerWatts = range(values.powerWatts(), 10000);
        this.memoryType = text(values.memoryType());
        this.socket = text(values.socket());
        this.interfaceType = text(values.interfaceType());
        this.formFactor = text(values.formFactor());
    }

    private static Integer range(Integer value, int max) {
        if (value != null && (value < 1 || value > max)) {
            throw new IllegalArgumentException("Geçersiz teknik değer");
        }
        return value;
    }

    private static String text(String value) {
        if (value == null) return null;
        if (value.isBlank() || value.length() > 32
                || value.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException("Geçersiz teknik metin");
        }
        return value.strip();
    }
}
