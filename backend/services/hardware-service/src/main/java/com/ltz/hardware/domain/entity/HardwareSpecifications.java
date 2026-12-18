package com.ltz.hardware.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Bileşen/ürün teknik değerleri; {@code hardware_products} ve {@code hardware_profile_components}
 * tablolarına gömülü ({@code @Embeddable}) kolonlar olarak yazılır. Sayısal alanlar pozitif ve
 * üst sınırlıdır (kapasite en çok {@value #CAPACITY_GB_MAX} GB, saat {@value #CLOCK_MHZ_MAX} MHz,
 * çekirdek {@value #CORE_COUNT_MAX}, güç {@value #POWER_WATTS_MAX} W); metinler en çok
 * {@value #TEXT_MAX_LENGTH} karakterdir, {@code <}, {@code >} ve kontrol karakteri içeremez.
 * null değer "bilinmiyor" demektir.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HardwareSpecifications {
    /** Sayısal teknik değerlerin en küçük değeri (sıfır ve negatif reddedilir); DTO {@code @Min(1)} ile aynıdır. */
    public static final int MIN_VALUE = 1;
    /** Kapasite üst sınırı (GB), 1 PiB; katalog süzgeci DTO {@code @Max} değeriyle aynıdır. */
    public static final int CAPACITY_GB_MAX = 1048576;
    /** Saat hızı üst sınırı (MHz); katalog süzgeci DTO {@code @Max} değeriyle aynıdır. */
    public static final int CLOCK_MHZ_MAX = 20000;
    /** Çekirdek sayısı üst sınırı; katalog süzgeci DTO {@code @Max} değeriyle aynıdır. */
    public static final int CORE_COUNT_MAX = 1024;
    /** Güç (watt) üst sınırı; katalog süzgeci DTO {@code @Max} değeriyle aynıdır. */
    public static final int POWER_WATTS_MAX = 10000;
    /** Metin değerlerinin üst sınırı; metin kolonları ve katalog süzgeci DTO {@code @Size} değeriyle aynıdır. */
    public static final int TEXT_MAX_LENGTH = 32;

    @Column(name = "capacity_gb")
    private Integer capacityGb;
    @Column(name = "clock_mhz")
    private Integer clockMhz;
    @Column(name = "core_count")
    private Integer coreCount;
    @Column(name = "power_watts")
    private Integer powerWatts;
    @Column(name = "memory_type", length = TEXT_MAX_LENGTH)
    private String memoryType;
    @Column(length = TEXT_MAX_LENGTH)
    private String socket;
    @Column(name = "interface_type", length = TEXT_MAX_LENGTH)
    private String interfaceType;
    @Column(name = "form_factor", length = TEXT_MAX_LENGTH)
    private String formFactor;

    /** Doğrulanmadan önceki ham teknik değerler; yapıcı bunları denetleyip alanlara atar. */
    public record Values(Integer capacityGb, Integer clockMhz, Integer coreCount, Integer powerWatts,
                         String memoryType, String socket, String interfaceType, String formFactor) { }

    /** Değerleri doğrulayarak oluşturur; geçersiz sayı veya metin IllegalArgumentException fırlatır. */
    public HardwareSpecifications(Values values) {
        this.capacityGb = range(values.capacityGb(), CAPACITY_GB_MAX);
        this.clockMhz = range(values.clockMhz(), CLOCK_MHZ_MAX);
        this.coreCount = range(values.coreCount(), CORE_COUNT_MAX);
        this.powerWatts = range(values.powerWatts(), POWER_WATTS_MAX);
        this.memoryType = text(values.memoryType());
        this.socket = text(values.socket());
        this.interfaceType = text(values.interfaceType());
        this.formFactor = text(values.formFactor());
    }

    /** null ("bilinmiyor") geçerlidir; verilmişse {@code [MIN_VALUE, max]} aralığında olmalıdır. */
    private static Integer range(Integer value, int max) {
        if (value != null && (value < MIN_VALUE || value > max)) {
            throw new IllegalArgumentException("Geçersiz teknik değer");
        }
        return value;
    }

    /** null geçerlidir; verilmişse boş olamaz, sınırı aşamaz ve yasaklı karakter içeremez; kırpılarak döner. */
    private static String text(String value) {
        if (value == null) return null;
        if (value.isBlank() || value.length() > TEXT_MAX_LENGTH
                || value.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '<' || c == '>')) {
            throw new IllegalArgumentException("Geçersiz teknik metin");
        }
        return value.strip();
    }
}
