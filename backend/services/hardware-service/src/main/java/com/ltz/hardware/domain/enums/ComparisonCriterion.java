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
    CPU_CORE_COUNT(ComponentCategory.CPU, "coreCount", "", HIGHER, pcPart("coreCount"), icecat("coreCount")),
    CPU_BASE_CLOCK(ComponentCategory.CPU, "baseClockMhz", "MHz", HIGHER, pcPart("clockMhz"), icecat("baseClockMhz")),
    CPU_BOOST_CLOCK(ComponentCategory.CPU, "boostClockMhz", "MHz", HIGHER, pcPart("boostClockMhz"), icecat("boostClockMhz")),
    CPU_TDP(ComponentCategory.CPU, "tdpWatts", "W", LOWER, pcPart("powerWatts"), icecat("powerWatts")),
    CPU_MICROARCHITECTURE(ComponentCategory.CPU, "microarchitecture", "", MATCH, pcPart("microarchitecture")),

    GPU_VRAM(ComponentCategory.GPU, "vramGb", "GB", HIGHER, pcPart("capacityGb")),
    GPU_BASE_CLOCK(ComponentCategory.GPU, "baseClockMhz", "MHz", HIGHER, pcPart("clockMhz")),
    GPU_BOOST_CLOCK(ComponentCategory.GPU, "boostClockMhz", "MHz", HIGHER, pcPart("boostClockMhz")),
    GPU_LENGTH(ComponentCategory.GPU, "lengthMm", "mm", LOWER, pcPart("lengthMm")),
    GPU_CHIPSET(ComponentCategory.GPU, "chipset", "", MATCH, pcPart("chipset")),

    RAM_CAPACITY(ComponentCategory.RAM, "capacityGb", "GB", HIGHER, pcPart("capacityGb"), icecat("capacityGb")),
    // PC_PART clockMhz alanı "MHz" etiketli olsa da speed[1] verisidir ve gerçekte MT/s hızıdır.
    RAM_DATA_RATE(ComponentCategory.RAM, "dataRateMts", "MT/s", HIGHER,
            pcPart("clockMhz", "speed[1]", "MT/s"), icecat("transferRateMt")),
    RAM_TRUE_LATENCY(ComponentCategory.RAM, "trueLatencyNs", "ns", LOWER),
    RAM_MEMORY_TYPE(ComponentCategory.RAM, "memoryType", "", MATCH, pcPart("memoryType"), icecat("memoryType")),

    STORAGE_CAPACITY(ComponentCategory.STORAGE, "capacityGb", "GB", HIGHER, pcPart("capacityGb"), icecat("capacityGb")),
    STORAGE_TYPE(ComponentCategory.STORAGE, "storageType", "", MATCH, pcPart("storageType"), icecat("storageType")),
    STORAGE_INTERFACE(ComponentCategory.STORAGE, "interfaceType", "", MATCH, pcPart("interfaceType"), icecat("interfaceType")),
    STORAGE_FORM_FACTOR(ComponentCategory.STORAGE, "formFactor", "", MATCH, pcPart("formFactor"), icecat("formFactor")),

    MOTHERBOARD_SOCKET(ComponentCategory.MOTHERBOARD, "socket", "", MATCH, pcPart("socket"), icecat("socket")),
    MOTHERBOARD_FORM_FACTOR(ComponentCategory.MOTHERBOARD, "formFactor", "", MATCH, pcPart("formFactor"), icecat("formFactor")),
    MOTHERBOARD_MAX_MEMORY(ComponentCategory.MOTHERBOARD, "maximumMemoryGb", "GB", HIGHER, pcPart("maximumMemoryGb")),
    MOTHERBOARD_MEMORY_SLOTS(ComponentCategory.MOTHERBOARD, "memorySlots", "", HIGHER, pcPart("memorySlots"), icecat("memorySlots"));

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
