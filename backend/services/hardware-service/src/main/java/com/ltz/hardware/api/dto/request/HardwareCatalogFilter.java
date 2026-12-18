package com.ltz.hardware.api.dto.request;

import com.ltz.hardware.domain.entity.HardwareBrand;
import com.ltz.hardware.domain.entity.HardwareSpecifications;
import com.ltz.hardware.domain.enums.ComponentCategory;
import com.ltz.hardware.domain.enums.GpuVendor;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Katalog filtresi. Liste alanları çoklu seçimdir: değerler kendi içinde VEYA, farklı alanlar VE ile birleşir.
 * Aynı parametre tekrarlanarak gönderilir ({@code socket=AM5&socket=LGA1700}); boş liste filtre uygulamaz.
 */
public record HardwareCatalogFilter(
        @Size(max = HardwareCatalogFilter.SEARCH_QUERY_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT_OR_EMPTY) String q,
        ComponentCategory category,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES) List<UUID> brandId,
        @Size(max = HardwareBrand.NAME_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT_OR_EMPTY) String brand,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CAPACITY_GB_MAX) Integer minCapacityGb,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CAPACITY_GB_MAX) Integer maxCapacityGb,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CLOCK_MHZ_MAX) Integer minClockMhz,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CLOCK_MHZ_MAX) Integer maxClockMhz,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CORE_COUNT_MAX) Integer minCoreCount,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CORE_COUNT_MAX) Integer maxCoreCount,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.POWER_WATTS_MAX) Integer minPowerWatts,
        @Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.POWER_WATTS_MAX) Integer maxPowerWatts,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> memoryType,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> socket,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> interfaceType,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> formFactor,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareCatalogFilter.CHIPSET_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> chipset,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Size(max = HardwareSpecifications.TEXT_MAX_LENGTH) @Pattern(regexp = RequestText.SAFE_TEXT) String> storageType,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CAPACITY_GB_MAX) Integer> maximumMemoryGb,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareCatalogFilter.MAX_MEMORY_SLOTS) Integer> memorySlots,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareCatalogFilter.MAX_CAS_LATENCY) Integer> casLatency,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CAPACITY_GB_MAX) Integer> capacityGb,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CLOCK_MHZ_MAX) Integer> clockMhz,
        @Size(max = HardwareCatalogFilter.MAX_FILTER_VALUES)
        List<@Min(HardwareSpecifications.MIN_VALUE) @Max(HardwareSpecifications.CORE_COUNT_MAX) Integer> coreCount,
        /** Ekran kartı çip üreticisi (NVIDIA, AMD, INTEL); kayıtlı yonga adının başından türetilir. */
        @Size(max = HardwareCatalogFilter.GPU_VENDOR_COUNT) List<GpuVendor> gpuVendor,
        /** Yalnız {@code true} filtreler: kayıtlı tümleşik grafiği olan işlemciler. {@code false}/boş filtre uygulamaz. */
        Boolean integratedGraphics) {

    /** Arama metni üst sınırı; model adı sınırından ayrı tutulur, çünkü yalnız istek boyutunu sınırlar. */
    public static final int SEARCH_QUERY_MAX_LENGTH = 160;
    /** Her liste filtresinde en çok kaç değer seçilebilir (sorgu parametresi sayısını sınırlar). */
    public static final int MAX_FILTER_VALUES = 50;
    /** Yonga adı değeri üst sınırı; domain'de karşılığı olan bir sınır sabiti yoktur. */
    public static final int CHIPSET_MAX_LENGTH = 100;
    /** Bellek yuvası sayısı filtresinin üst sınırı; domain'de karşılığı olan bir sınır sabiti yoktur. */
    public static final int MAX_MEMORY_SLOTS = 1024;
    /** CAS gecikmesi filtresinin üst sınırı; domain'de karşılığı olan bir sınır sabiti yoktur. */
    public static final int MAX_CAS_LATENCY = 200;
    /** {@link GpuVendor} değer sayısı; anotasyon sabit gerektirdiği için elle tutulur, enum büyürse güncellenmelidir. */
    public static final int GPU_VENDOR_COUNT = 3;

    /** Liste alanlarını null yerine boş, tekrarsız ve değiştirilemez listeye çevirir; böylece sorgu katmanı null denetlemez. */
    public HardwareCatalogFilter {
        brandId = list(brandId); memoryType = list(memoryType); socket = list(socket); interfaceType = list(interfaceType);
        formFactor = list(formFactor); chipset = list(chipset); storageType = list(storageType);
        maximumMemoryGb = list(maximumMemoryGb); memorySlots = list(memorySlots); casLatency = list(casLatency);
        capacityGb = list(capacityGb); clockMhz = list(clockMhz); coreCount = list(coreCount); gpuVendor = list(gpuVendor);
    }

    /** Alt sınır üst sınırı aşamaz; sınırlardan biri verilmemişse o aralık denetlenmez. */
    @AssertTrue
    public boolean isRangesValid() {
        return ordered(minCapacityGb, maxCapacityGb) && ordered(minClockMhz, maxClockMhz)
                && ordered(minCoreCount, maxCoreCount) && ordered(minPowerWatts, maxPowerWatts);
    }

    private static boolean ordered(Integer min, Integer max) { return min == null || max == null || min <= max; }

    /** Boş/null olmayan, tekrarsız ve değiştirilemez liste; null öğeler atılır. */
    private static <T> List<T> list(List<T> values) {
        return values == null ? List.of() : values.stream().filter(java.util.Objects::nonNull).distinct().toList();
    }
}
