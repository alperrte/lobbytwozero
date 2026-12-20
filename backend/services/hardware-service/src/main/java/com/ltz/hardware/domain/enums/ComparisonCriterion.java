package com.ltz.hardware.domain.enums;

import static com.ltz.hardware.domain.entity.ComparisonSourceKey.icecat;
import static com.ltz.hardware.domain.entity.ComparisonSourceKey.pcPart;
import static com.ltz.hardware.domain.enums.ComparisonPreference.HIGHER;
import static com.ltz.hardware.domain.enums.ComparisonPreference.LOWER;
import static com.ltz.hardware.domain.enums.ComparisonPreference.MATCH;

import com.ltz.hardware.domain.entity.ComparisonSourceKey;
import java.util.List;

/**
 * Kategori bazında karşılaştırılan ölçütler. {@code unit} ölçütün kanonik birimidir (kaynak
 * değerler buna çevrilir); {@code sourceKeys} her sağlayıcıdaki tipli anahtarı söyler.
 * {@link #RAM_TRUE_LATENCY} türetilmiş olduğundan kaynak anahtarı taşımaz: değer CL x 2000 / MT/s
 * formülüyle ComparisonValueResolver'da hesaplanır. {@link #GPU_VRAM} PC_PART verisinde
 * {@code capacityGb} anahtarından okunur.
 */
public enum ComparisonCriterion {
    CPU_CORE_COUNT(ComponentCategory.CPU, SpecKey.CORE_COUNT, "", HIGHER, pcPart(SpecKey.CORE_COUNT), icecat(SpecKey.CORE_COUNT)),
    CPU_BASE_CLOCK(ComponentCategory.CPU, SpecKey.BASE_CLOCK_MHZ, "MHz", HIGHER, pcPart(SpecKey.CLOCK_MHZ), icecat(SpecKey.BASE_CLOCK_MHZ)),
    CPU_BOOST_CLOCK(ComponentCategory.CPU, SpecKey.BOOST_CLOCK_MHZ, "MHz", HIGHER, pcPart(SpecKey.BOOST_CLOCK_MHZ), icecat(SpecKey.BOOST_CLOCK_MHZ)),
    CPU_TDP(ComponentCategory.CPU, "tdpWatts", "W", LOWER, pcPart("powerWatts"), icecat("powerWatts")),
    CPU_MICROARCHITECTURE(ComponentCategory.CPU, "microarchitecture", "", MATCH, pcPart("microarchitecture")),

    GPU_VRAM(ComponentCategory.GPU, "vramGb", "GB", HIGHER, pcPart(SpecKey.CAPACITY_GB)),
    GPU_BASE_CLOCK(ComponentCategory.GPU, SpecKey.BASE_CLOCK_MHZ, "MHz", HIGHER, pcPart(SpecKey.CLOCK_MHZ)),
    GPU_BOOST_CLOCK(ComponentCategory.GPU, SpecKey.BOOST_CLOCK_MHZ, "MHz", HIGHER, pcPart(SpecKey.BOOST_CLOCK_MHZ)),
    GPU_LENGTH(ComponentCategory.GPU, "lengthMm", "mm", LOWER, pcPart("lengthMm")),
    GPU_CHIPSET(ComponentCategory.GPU, "chipset", "", MATCH, pcPart("chipset")),

    RAM_CAPACITY(ComponentCategory.RAM, SpecKey.CAPACITY_GB, "GB", HIGHER, pcPart(SpecKey.CAPACITY_GB), icecat(SpecKey.CAPACITY_GB)),
    // PC_PART clockMhz alanı "MHz" etiketli olsa da speed[1] verisidir ve gerçekte MT/s hızıdır.
    RAM_DATA_RATE(ComponentCategory.RAM, "dataRateMts", "MT/s", HIGHER,
            pcPart(SpecKey.CLOCK_MHZ, "speed[1]", "MT/s"), icecat("transferRateMt")),
    RAM_TRUE_LATENCY(ComponentCategory.RAM, "trueLatencyNs", "ns", LOWER),
    RAM_MEMORY_TYPE(ComponentCategory.RAM, SpecKey.MEMORY_TYPE, "", MATCH, pcPart(SpecKey.MEMORY_TYPE), icecat(SpecKey.MEMORY_TYPE)),

    STORAGE_CAPACITY(ComponentCategory.STORAGE, SpecKey.CAPACITY_GB, "GB", HIGHER, pcPart(SpecKey.CAPACITY_GB), icecat(SpecKey.CAPACITY_GB)),
    STORAGE_TYPE(ComponentCategory.STORAGE, SpecKey.STORAGE_TYPE, "", MATCH, pcPart(SpecKey.STORAGE_TYPE), icecat(SpecKey.STORAGE_TYPE)),
    STORAGE_INTERFACE(ComponentCategory.STORAGE, SpecKey.INTERFACE_TYPE, "", MATCH, pcPart(SpecKey.INTERFACE_TYPE), icecat(SpecKey.INTERFACE_TYPE)),
    STORAGE_FORM_FACTOR(ComponentCategory.STORAGE, SpecKey.FORM_FACTOR, "", MATCH, pcPart(SpecKey.FORM_FACTOR), icecat(SpecKey.FORM_FACTOR)),

    MOTHERBOARD_SOCKET(ComponentCategory.MOTHERBOARD, SpecKey.SOCKET, "", MATCH, pcPart(SpecKey.SOCKET), icecat(SpecKey.SOCKET)),
    MOTHERBOARD_FORM_FACTOR(ComponentCategory.MOTHERBOARD, SpecKey.FORM_FACTOR, "", MATCH, pcPart(SpecKey.FORM_FACTOR), icecat(SpecKey.FORM_FACTOR)),
    MOTHERBOARD_MAX_MEMORY(ComponentCategory.MOTHERBOARD, "maximumMemoryGb", "GB", HIGHER, pcPart("maximumMemoryGb")),
    MOTHERBOARD_MEMORY_SLOTS(ComponentCategory.MOTHERBOARD, SpecKey.MEMORY_SLOTS, "", HIGHER, pcPart(SpecKey.MEMORY_SLOTS), icecat(SpecKey.MEMORY_SLOTS));

    /**
     * Birden çok ölçütte geçen kanonik özellik anahtarları. Enum sabitleri kendi sınıflarının statik
     * alanlarına erişemediği için ayrı tutulur.
     */
    private static final class SpecKey {
        private static final String CORE_COUNT = "coreCount";
        private static final String BASE_CLOCK_MHZ = "baseClockMhz";
        private static final String CLOCK_MHZ = "clockMhz";
        private static final String BOOST_CLOCK_MHZ = "boostClockMhz";
        private static final String CAPACITY_GB = "capacityGb";
        private static final String MEMORY_TYPE = "memoryType";
        private static final String STORAGE_TYPE = "storageType";
        private static final String INTERFACE_TYPE = "interfaceType";
        private static final String FORM_FACTOR = "formFactor";
        private static final String SOCKET = "socket";
        private static final String MEMORY_SLOTS = "memorySlots";

        private SpecKey() { }
    }

    private final ComponentCategory category;
    private final String key;
    private final String unit;
    private final ComparisonPreference preference;
    private final List<ComparisonSourceKey> sourceKeys;

    ComparisonCriterion(ComponentCategory category, String key, String unit, ComparisonPreference preference,
            ComparisonSourceKey... sourceKeys) {
        this.category = category;
        this.key = key;
        this.unit = unit;
        this.preference = preference;
        this.sourceKeys = List.of(sourceKeys);
    }

    public ComponentCategory category() { return category; }
    public String key() { return key; }
    public String unit() { return unit; }
    public ComparisonPreference preference() { return preference; }
    public List<ComparisonSourceKey> sourceKeys() { return sourceKeys; }

    /**
     * RAM hızı ve gerçek gecikme yalnız aynı bellek neslinde (DDR4/DDR5...) anlamlı
     * karşılaştırılır.
     */
    public boolean generationBound() {
        return this == RAM_DATA_RATE || this == RAM_TRUE_LATENCY;
    }
}
