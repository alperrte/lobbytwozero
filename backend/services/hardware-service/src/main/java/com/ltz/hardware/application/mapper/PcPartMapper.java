package com.ltz.hardware.application.mapper;

import com.ltz.hardware.domain.entity.CatalogText;
import com.ltz.hardware.domain.entity.HardwareCatalogContent.Value;
import com.ltz.hardware.domain.entity.HardwareProduct;
import com.ltz.hardware.domain.entity.HardwareSpecifications;
import com.ltz.hardware.domain.entity.PcPartProduct;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * PC parça veri setindeki satırı katalog ürününe ve tipli özelliklere çevirir. Kategori başına izinli alanlar
 * beyaz listededir; birimler normalize edilir (GHz MHz'e, vb.). Kimlik özeti kategori, normalize ad ve içerikten
 * SHA-256 ile üretilir; değerler 0-1.048.576 aralığında olmalıdır. Geçersiz satır
 * {@code IllegalArgumentException("INVALID_TECHNICAL_ROW")} fırlatır.
 */
@Component
public class PcPartMapper {
    private static final String CORE_CLOCK = "core_clock";
    private static final String MICROARCHITECTURE = "microarchitecture";
    private static final String BOOST_CLOCK = "boost_clock";
    private static final String COLOR = "color";
    private static final String CHIPSET = "chipset";
    private static final String SOURCE_FORM_FACTOR = "form_factor";
    private static final String SOCKET = "socket";
    private static final String SPEED = "speed";
    private static final String MODULES = "modules";
    private static final String CLOCK_MHZ = "clockMhz";
    private static final String CAPACITY_GB = "capacityGb";
    private static final String FORM_FACTOR = "formFactor";
    private static final String SMT = "smt";
    private static final String TYPE = "type";
    private static final String NAME = "name";
    private static final String SOURCE_CORE_COUNT = "core_count";
    private static final String TDP = "tdp";
    private static final String CORE_COUNT = "coreCount";
    private static final String POWER_WATTS = "powerWatts";
    private static final String MEMORY_TYPE = "memoryType";
    private static final String INTERFACE_TYPE = "interfaceType";
    private static final String BOOST_CLOCK_MHZ = "boostClockMhz";
    private static final String STORAGE_TYPE = "storageType";
    /** Ad ve metin alanlarının üst sınırı; ad modeli içerdiği için ürün modeli sütununa sığmalıdır. */
    private static final int TEXT_MAX_LENGTH = HardwareProduct.MODEL_MAX_LENGTH;
    /** Veri setindeki her sayısal değerin üst sınırı; tipli alanlardaki en büyük sınırla (kapasite) aynıdır. */
    private static final BigDecimal MAX_NUMBER = BigDecimal.valueOf(HardwareSpecifications.CAPACITY_GB_MAX);
    /** Veri setinde GHz verilen saat değerleri MHz'e çevrilir. */
    private static final BigDecimal MHZ_PER_GHZ = BigDecimal.valueOf(1000);
    /** Geçerli DDR nesil aralığı (DDR1-DDR5); bunun dışındaki hız verisi satırı geçersiz kılar. */
    private static final int MIN_DDR_GENERATION = 1;
    private static final int MAX_DDR_GENERATION = 5;
    /** {@code speed} ve {@code modules} alanları {@code [değer, değer]} çiftidir. */
    private static final int PAIR_SIZE = 2;
    private static final Map<ComponentCategory, List<String>> FIELDS = Map.of(
            ComponentCategory.CPU, List.of(SOURCE_CORE_COUNT, CORE_CLOCK, BOOST_CLOCK, MICROARCHITECTURE, TDP, "graphics", SMT),
            ComponentCategory.GPU, List.of(CHIPSET, "memory", CORE_CLOCK, BOOST_CLOCK, COLOR, "length"),
            ComponentCategory.MOTHERBOARD, List.of(SOCKET, SOURCE_FORM_FACTOR, "max_memory", "memory_slots", COLOR),
            ComponentCategory.RAM, List.of(SPEED, MODULES, COLOR, "first_word_latency", "cas_latency"),
            ComponentCategory.STORAGE, List.of("capacity", TYPE, "cache", SOURCE_FORM_FACTOR, "interface"));
    private static final List<String> MULTI_WORD_BRANDS = List.of(
            "Western Digital", "Silicon Power", "SK Hynix", "Super Talent", "Neo Forza", "Water Panther",
            "Fantom Drives", "Oyen Digital", "Club 3D");
    private final ObjectMapper json;

    public PcPartMapper(ObjectMapper json) { this.json = json; }

    /** Veri setindeki alan adı bu kategoride izinli mi (beyaz liste); bilinmeyen alanlar okuyucu tarafından reddedilir. */
    public static boolean allowed(ComponentCategory category, String field) {
        return NAME.equals(field) || FIELDS.getOrDefault(category, List.of()).contains(field);
    }

    /**
     * Bir veri seti satırını ürüne çevirir. Marka, bilinen çok sözcüklü markalardan biri ya da adın ilk sözcüğüdür; model
     * adın geri kalanıdır. İki özet üretilir: kimlik (kategori, normalize ad, içerik) ürünü tanır, içerik özeti değişimi tespit eder.
     * Tipli alanlara yalnız tam sayıya dönüşebilen değerler yazılır; ham değerler teknik veride aynen kalır.
     */
    public PcPartProduct map(ComponentCategory category, JsonNode row) {
        if (!FIELDS.containsKey(category) || !row.isObject()) throw invalid();
        String name = text(row.get(NAME), TEXT_MAX_LENGTH);
        if (name == null) throw invalid();
        String brand = MULTI_WORD_BRANDS.stream().filter(b -> name.startsWith(b + " ")).findFirst()
                .orElseGet(() -> name.split(" ", 2)[0]);
        String model = name.length() > brand.length() ? name.substring(brand.length()).strip() : name;
        var technical = new TreeMap<String, Value>();
        switch (category) {
            case CPU -> cpu(row, technical);
            case GPU -> gpu(row, technical);
            case MOTHERBOARD -> motherboard(row, technical);
            case RAM -> memory(row, technical);
            case STORAGE -> storage(row, technical);
            default -> throw invalid();
        }
        var specs = new HardwareSpecifications(new HardwareSpecifications.Values(
                exactInteger(technical, CAPACITY_GB), exactInteger(technical, CLOCK_MHZ),
                exactInteger(technical, CORE_COUNT), exactInteger(technical, POWER_WATTS),
                textValue(technical, MEMORY_TYPE), textValue(technical, SOCKET),
                textValue(technical, INTERFACE_TYPE), textValue(technical, FORM_FACTOR)));
        String content = json.writeValueAsString(technical);
        String identity = digest("pc-part-v1\n" + category.name() + "\n" + CatalogText.normalize(name, TEXT_MAX_LENGTH) + "\n" + content);
        return new PcPartProduct(category, name, model, brand, identity, digest(name + "\n" + content), specs,
                Collections.unmodifiableMap(technical));
    }

    private static void cpu(JsonNode row, Map<String, Value> out) {
        number(row, out, SOURCE_CORE_COUNT, CORE_COUNT, "", BigDecimal.ONE);
        number(row, out, CORE_CLOCK, CLOCK_MHZ, "MHz", MHZ_PER_GHZ);
        number(row, out, BOOST_CLOCK, BOOST_CLOCK_MHZ, "MHz", MHZ_PER_GHZ);
        number(row, out, TDP, POWER_WATTS, "W", BigDecimal.ONE);
        string(row, out, MICROARCHITECTURE, MICROARCHITECTURE, "");
        string(row, out, "graphics", "integratedGraphics", "");
        if (row.has(SMT)) {
            var smt = row.get(SMT);
            if (!smt.isNull() && !smt.isBoolean()) throw invalid();
            out.put(SMT, new Value(null, smt.isNull() ? null : smt.asString(), "", SMT));
        }
    }

    private static void motherboard(JsonNode row, Map<String, Value> out) {
        string(row, out, SOCKET, SOCKET, "");
        string(row, out, SOURCE_FORM_FACTOR, FORM_FACTOR, "");
        number(row, out, "max_memory", "maximumMemoryGb", "GB", BigDecimal.ONE);
        number(row, out, "memory_slots", "memorySlots", "", BigDecimal.ONE);
        string(row, out, COLOR, COLOR, "");
    }

    private static void gpu(JsonNode row, Map<String, Value> out) {
        string(row, out, CHIPSET, CHIPSET, "");
        number(row, out, "memory", CAPACITY_GB, "GB", BigDecimal.ONE);
        number(row, out, CORE_CLOCK, CLOCK_MHZ, "MHz", BigDecimal.ONE);
        number(row, out, BOOST_CLOCK, BOOST_CLOCK_MHZ, "MHz", BigDecimal.ONE);
        number(row, out, "length", "lengthMm", "mm", BigDecimal.ONE);
        string(row, out, COLOR, COLOR, "");
    }

    private static void memory(JsonNode row, Map<String, Value> out) {
        JsonNode speed = row.get(SPEED);
        if (speed != null && speed.isArray()) {
            pair(speed);
            BigDecimal generation = decimal(speed.get(0));
            if (generation != null && (generation.scale() > 0 || generation.intValue() < MIN_DDR_GENERATION
                    || generation.intValue() > MAX_DDR_GENERATION)) {
                throw invalid();
            }
            out.put(MEMORY_TYPE, new Value(null, generation == null ? null : "DDR" + generation.toPlainString(), "", "speed[0]"));
            out.put(CLOCK_MHZ, new Value(decimal(speed.get(1)), null, "MHz", "speed[1]"));
        } else number(row, out, SPEED, CLOCK_MHZ, "MHz", BigDecimal.ONE);
        JsonNode modules = row.get(MODULES);
        if (modules != null && !modules.isNull()) {
            pair(modules);
            BigDecimal count = decimal(modules.get(0));
            BigDecimal size = decimal(modules.get(1));
            out.put("moduleCount", new Value(count, null, "", "modules[0]"));
            out.put("moduleCapacityGb", new Value(size, null, "GB", "modules[1]"));
            out.put(CAPACITY_GB, new Value(count == null || size == null ? null : count.multiply(size), null, "GB", MODULES));
        } else if (modules != null) out.put(CAPACITY_GB, new Value(null, null, "GB", MODULES));
        number(row, out, "first_word_latency", "firstWordLatencyNs", "ns", BigDecimal.ONE);
        number(row, out, "cas_latency", "casLatency", "", BigDecimal.ONE);
        string(row, out, COLOR, COLOR, "");
    }

    private static void storage(JsonNode row, Map<String, Value> out) {
        number(row, out, "capacity", CAPACITY_GB, "GB", BigDecimal.ONE);
        number(row, out, "cache", "cacheMb", "MB", BigDecimal.ONE);
        string(row, out, "interface", INTERFACE_TYPE, "");
        JsonNode form = row.get(SOURCE_FORM_FACTOR);
        if (form != null && form.isNumber()) {
            BigDecimal value = decimal(form);
            if (value == null) throw invalid();
            out.put(FORM_FACTOR, new Value(value, value.toPlainString(), "in", SOURCE_FORM_FACTOR));
        } else string(row, out, SOURCE_FORM_FACTOR, FORM_FACTOR, "");
        JsonNode type = row.get(TYPE);
        if (type != null && type.isNumber()) {
            out.put("rotationRpm", new Value(decimal(type), null, "RPM", TYPE));
            out.put(STORAGE_TYPE, new Value(null, "HDD", "", TYPE));
        } else string(row, out, TYPE, STORAGE_TYPE, "");
    }

    private static void pair(JsonNode value) {
        if (!value.isArray() || value.size() != PAIR_SIZE) throw invalid();
    }

    /** Sayısal alanı {@code factor} ile ölçekleyip yazar (ör. GHz -> MHz için {@link #MHZ_PER_GHZ}); alan yoksa dokunmaz. */
    private static void number(JsonNode row, Map<String, Value> out, String field, String key, String unit, BigDecimal factor) {
        if (!row.has(field)) return;
        BigDecimal value = decimal(row.get(field));
        out.put(key, new Value(value == null ? null : value.multiply(factor).stripTrailingZeros(), null, unit, field));
    }

    private static void string(JsonNode row, Map<String, Value> out, String field, String key, String unit) {
        if (row.has(field)) out.put(key, new Value(null, text(row.get(field), TEXT_MAX_LENGTH), unit, field));
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (!node.isNumber()) throw invalid();
        BigDecimal value = node.decimalValue().stripTrailingZeros();
        if (value.signum() < 0 || value.compareTo(MAX_NUMBER) > 0) throw invalid();
        return value;
    }

    private static String text(JsonNode node, int max) {
        if (node == null || node.isNull()) return null;
        if (!node.isString()) throw invalid();
        return CatalogText.clean(node.asString(), max);
    }

    private static Integer exactInteger(Map<String, Value> values, String key) {
        Value value = values.get(key);
        if (value == null || value.number() == null || value.number().signum() == 0) return null;
        try { return value.number().intValueExact(); }
        catch (ArithmeticException _) { return null; } // Kesirli değer tipli alana sığmaz; boş kalır, ham teknik veride durur.
    }

    private static String textValue(Map<String, Value> values, String key) {
        Value value = values.get(key);
        return value == null ? null : value.text();
    }

    public static String digest(String text) { return digest(text.getBytes(StandardCharsets.UTF_8)); }

    public static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 kullanılamıyor", exception); }
    }

    private static IllegalArgumentException invalid() { return new IllegalArgumentException("INVALID_TECHNICAL_ROW"); }
}
