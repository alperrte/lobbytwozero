package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/**
 * Icecat özellik adlarını (küçük harfli) kategori başına standart anahtarlara eşler ve değerleri
 * hedef birime çevirir. Alanın birimi null ise metin olduğu gibi saklanır; aksi halde değer sayı
 * olmalı ve 0'dan büyük, en çok {@code maximum} olmalıdır, yoksa atlanır. Aynı anahtar için ilk
 * eşleşme kazanır. Maksimumlar gerçekçi olmayan (bozuk) kaynak değerlerini ayıklamak içindir.
 */
final class IcecatSpecificationMapping {
    private static final String BASE_CLOCK_MHZ = "baseClockMhz";
    private static final String FORM_FACTOR = "formFactor";
    private static final String CAPACITY_GB = "capacityGb";
    private static final String MHZ = "MHz";
    private static final String GB = "GB";
    private static final String MB = "MB";
    private static final String MT_S = "MT/s";
    /** Metin alanlarında sayısal üst sınır yoktur; birimi null olan alanlar bu değeri taşır. */
    private static final int TEXT_ONLY = 0;
    private static final int MAX_CORES = 1024;
    private static final int MAX_THREADS = 4096;
    private static final int MAX_CLOCK_MHZ = 20_000;
    private static final int MAX_POWER_W = 10_000;
    private static final int MAX_CACHE_MB = 4096;
    private static final int MAX_MEMORY_SLOTS = 64;
    private static final int MAX_CAPACITY_GB = 1_048_576;
    private static final int MAX_TRANSFER_RATE_MT = 40_000;
    private static final int MAX_CAS_LATENCY = 256;
    private static final int MAX_MODULES = 128;
    private static final int MAX_THROUGHPUT_MBPS = 100_000;
    /** Birim dönüşümleri ondalık (1000 tabanlı) yapılır: GHz→MHz, TB→GB, MB→GB, KB→MB. */
    private static final int UNIT_FACTOR = 1000;
    /** Bölmede kullanılan ondalık ölçek; kaynak değerler en çok 6 ondalıklıdır. */
    private static final int DECIMAL_SCALE = 6;

    private IcecatSpecificationMapping() { }

    /** Eşleme alanı: standart anahtar, hedef birim (null ise metin) ve izin verilen en büyük değer. */
    private record Field(String key, String unit, int maximum) { }

    private static final Map<String, Field> CPU = Map.ofEntries(
            Map.entry("processor socket", new Field("socket", null, TEXT_ONLY)),
            Map.entry("processor cores", new Field("coreCount", "", MAX_CORES)),
            Map.entry("processor threads", new Field("threadCount", "", MAX_THREADS)),
            Map.entry("processor base frequency", new Field(BASE_CLOCK_MHZ, MHZ, MAX_CLOCK_MHZ)),
            Map.entry("processor frequency", new Field(BASE_CLOCK_MHZ, MHZ, MAX_CLOCK_MHZ)),
            Map.entry("processor boost frequency", new Field("boostClockMhz", MHZ, MAX_CLOCK_MHZ)),
            Map.entry("thermal design power (tdp)", new Field("powerWatts", "W", MAX_POWER_W)),
            Map.entry("processor base power", new Field("powerWatts", "W", MAX_POWER_W)),
            Map.entry("processor cache", new Field("cacheMb", MB, MAX_CACHE_MB)));
    private static final Map<String, Field> BOARD = Map.of(
            "processor socket", new Field("socket", null, TEXT_ONLY),
            "motherboard chipset", new Field("chipset", null, TEXT_ONLY),
            "motherboard form factor", new Field(FORM_FACTOR, null, TEXT_ONLY),
            "supported memory types", new Field("memoryType", null, TEXT_ONLY),
            "number of memory slots", new Field("memorySlots", "", MAX_MEMORY_SLOTS),
            "storage drive interfaces", new Field("interfaceType", null, TEXT_ONLY));
    private static final Map<String, Field> RAM = Map.of(
            "internal memory", new Field(CAPACITY_GB, GB, MAX_CAPACITY_GB),
            "internal memory type", new Field("memoryType", null, TEXT_ONLY),
            "memory clock speed", new Field(BASE_CLOCK_MHZ, MHZ, MAX_CLOCK_MHZ),
            "memory data transfer rate", new Field("transferRateMt", MT_S, MAX_TRANSFER_RATE_MT),
            "memory form factor", new Field(FORM_FACTOR, null, TEXT_ONLY),
            "cas latency", new Field("casLatency", "", MAX_CAS_LATENCY),
            "number of memory modules", new Field("moduleCount", "", MAX_MODULES));
    private static final Map<String, Field> STORAGE = Map.of(
            "ssd capacity", new Field(CAPACITY_GB, GB, MAX_CAPACITY_GB),
            "hdd capacity", new Field(CAPACITY_GB, GB, MAX_CAPACITY_GB),
            "interface", new Field("interfaceType", null, TEXT_ONLY),
            "ssd form factor", new Field(FORM_FACTOR, null, TEXT_ONLY),
            "hdd size", new Field(FORM_FACTOR, null, TEXT_ONLY),
            "read speed", new Field("readMbps", "MB/s", MAX_THROUGHPUT_MBPS),
            "write speed", new Field("writeMbps", "MB/s", MAX_THROUGHPUT_MBPS),
            "nvme", new Field("nvme", null, TEXT_ONLY),
            "storage drive type", new Field("storageType", null, TEXT_ONLY));

    /** Özelliği kategorinin eşleme tablosunda arar; eşleşir ve sınırlar içindeyse {@code output}'a ekler. */
    static void map(Map<String, Value> output, ComponentCategory category, String name, String raw, String unit,
            String id) {
        var fields = switch (category) {
            case CPU -> CPU;
            case MOTHERBOARD -> BOARD;
            case RAM -> RAM;
            case STORAGE -> STORAGE;
            default -> Map.<String, Field>of();
        };
        var field = fields.get(name.toLowerCase(Locale.ROOT));
        if (field == null) return;
        if (field.unit() == null) {
            output.putIfAbsent(field.key(), new Value(null, raw, unit, id));
            return;
        }
        // Bazı RAM kayıtları hızı MT/s olarak MHz alanına yazar; doğru alana yönlendirilir.
        if (category == ComponentCategory.RAM && BASE_CLOCK_MHZ.equals(field.key()) && MT_S.equals(unit)) {
            field = new Field("transferRateMt", MT_S, MAX_TRANSFER_RATE_MT);
        }
        BigDecimal number = number(raw);
        BigDecimal converted = number == null ? null : convert(number, unit, field.unit());
        if (converted != null && converted.signum() > 0
                && converted.compareTo(BigDecimal.valueOf(field.maximum())) <= 0) {
            output.putIfAbsent(field.key(), new Value(converted, null, field.unit(), id));
        }
    }

    /** En çok 9 tam ve 6 ondalık basamaklı düz sayıları kabul eder; aralık, virgül veya birimli metin null olur. */
    private static BigDecimal number(String raw) {
        if (!raw.matches("\\d{1,9}(\\.\\d{1,6})?")) return null;
        return new BigDecimal(raw);
    }

    /**
     * Desteklenen dönüşümler: GHz→MHz, TB→GB, MB→GB, KB→MB (ondalık, 1000 tabanlı); başkası null
     * döner. Kaynak değer 6 ondalığa kadar gelir; 1000'e bölmek 9 ondalık üretebilir, bu yüzden 6
     * basamağa yuvarlanır (yuvarlama modu UNNECESSARY istisna fırlatırdı).
     */
    private static BigDecimal convert(BigDecimal number, String unit, String target) {
        String from = unit == null ? "" : unit;
        if (from.equals(target)) return number;
        if (MHZ.equals(target) && "GHz".equals(from)) return number.multiply(BigDecimal.valueOf(UNIT_FACTOR));
        if (GB.equals(target) && "TB".equals(from)) return number.multiply(BigDecimal.valueOf(UNIT_FACTOR));
        if (GB.equals(target) && MB.equals(from)) return divideByFactor(number);
        if (MB.equals(target) && "KB".equals(from)) return divideByFactor(number);
        return null;
    }

    private static BigDecimal divideByFactor(BigDecimal number) {
        return number.divide(BigDecimal.valueOf(UNIT_FACTOR), DECIMAL_SCALE, RoundingMode.HALF_UP);
    }
}
