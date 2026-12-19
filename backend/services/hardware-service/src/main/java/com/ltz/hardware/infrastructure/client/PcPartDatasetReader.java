package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.mapper.PcPartMapper;
import com.ltz.hardware.domain.entity.PcPartProduct;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;

/**
 * PC part veri setini yerel dizinden okur: manifest ({@code /catalog/pc-part-dataset.json}) dosya
 * adı, satır sayısı ve SHA-256 sabitler. Önce tüm dosyaların sağlama toplamı doğrulanır, sonra
 * satırlar akışla okunur; izin verilmeyen alanlar nesneleştirilmeden atlanır. Geçersiz satırlar
 * yalnız sayılır, hata kaydına kaynak veri yazılmaz. Ağ erişimi yoktur; veri çevrimdışı CLI
 * içe aktarmasının girdisidir.
 */
@Component
public class PcPartDatasetReader {
    private static final String MANIFEST_RESOURCE = "/catalog/pc-part-dataset.json";
    /** Veri dosyası üst sınırı (16 MB); tüm dosya sağlama toplamı için belleğe okunur. */
    private static final long MAX_DATASET_FILE_BYTES = 16_000_000L;
    /** Dosya başına en çok satır; yapısal bozulmaya ve şişirilmiş dosyaya karşı. */
    private static final int MAX_DATASET_ROWS = 100_000;
    public record FilePin(String file, ComponentCategory category, int count, String sha256) { }
    public record Manifest(String repository, String revision, List<FilePin> files) { }
    public record Issue(ComponentCategory category, int row, String code) { }
    public record FileResult(String sha256, int source, int accepted, int duplicates, int rejected) { }
    public record Dataset(String revision, Instant readAt, Map<String, FileResult> files,
            List<PcPartProduct> products, List<Issue> issues) { }
    private final ObjectMapper json;
    private final PcPartMapper mapper;

    public PcPartDatasetReader(ObjectMapper json, PcPartMapper mapper) { this.json = json; this.mapper = mapper; }

    /** Sınıf yolundaki manifesti okur; dosya adı, satır sayısı ve özetler buradan gelir. */
    public Manifest manifest() throws IOException {
        try (var stream = getClass().getResourceAsStream(MANIFEST_RESOURCE)) {
            if (stream == null) throw new IOException("DATASET_MANIFEST_MISSING");
            return json.readValue(stream, Manifest.class);
        }
    }

    /**
     * Manifestteki tüm dosyaları doğrular, sonra eşler. Sağlama toplamı veya boyut uyuşmazsa
     * hiçbir ürün üretilmeden hata verilir (veritabanına yarım veri girmez).
     */
    public Dataset read(Path directory) throws IOException {
        Manifest pin = manifest();
        var products = new ArrayList<PcPartProduct>();
        var issues = new ArrayList<Issue>();
        var files = new TreeMap<String, FileResult>();
        // Veritabanı işi üretmeden önce TÜM dosyalar doğrulanır.
        for (FilePin file : pin.files()) {
            Path input = directory.resolve(file.file());
            if (!Files.isRegularFile(input) || Files.size(input) > MAX_DATASET_FILE_BYTES
                    || !PcPartMapper.digest(Files.readAllBytes(input)).equals(file.sha256())) {
                throw new IOException("DATASET_CHECKSUM_MISMATCH: " + file.file());
            }
        }
        for (FilePin file : pin.files()) readFile(directory.resolve(file.file()), file, products, issues, files);
        return new Dataset(pin.revision(), Instant.now(), Map.copyOf(files), List.copyOf(products),
                List.copyOf(issues));
    }

    /**
     * Dosyadaki her satırı eşler; aynı kimlik tekrarlanırsa ilki kalır (duplicate), eşlenemeyen
     * satır reddedilir. Satır sayısı manifest ile uyuşmalıdır.
     */
    private void readFile(Path input, FilePin pin, List<PcPartProduct> products,
            List<Issue> issues, Map<String, FileResult> files) throws IOException {
        int rows = 0;
        int duplicates = 0;
        int rejected = 0;
        int accepted = 0;
        var identities = new HashSet<String>();
        try (var stream = Files.newInputStream(input); var parser = json.createParser(stream)) {
            if (parser.nextToken() != JsonToken.START_ARRAY) throw new IOException("DATASET_ARRAY_REQUIRED");
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                if (++rows > MAX_DATASET_ROWS || parser.currentToken() != JsonToken.START_OBJECT) {
                    throw new IOException("DATASET_STRUCTURE_INVALID");
                }
                var safe = readRow(parser, pin.category());
                try {
                    var product = mapper.map(pin.category(), safe);
                    if (identities.add(product.identity())) { products.add(product); accepted++; }
                    else duplicates++;
                } catch (IllegalArgumentException _) {
                    rejected++;
                    // Hata kaydına kaynak veri, istisna metni veya ürün adı yazılmaz.
                    issues.add(new Issue(pin.category(), rows, "INVALID_TECHNICAL_ROW"));
                }
            }
            if (parser.nextToken() != null || rows != pin.count()) throw new IOException("DATASET_COUNT_MISMATCH");
        }
        files.put(pin.file(), new FileResult(pin.sha256(), rows, accepted, duplicates, rejected));
    }

    /** Satırdan yalnız izinli alanları nesneleştirir; diğerleri okunmadan atlanır. */
    private tools.jackson.databind.node.ObjectNode readRow(tools.jackson.core.JsonParser parser,
            ComponentCategory category) {
        var safe = json.createObjectNode();
        while (parser.nextToken() != JsonToken.END_OBJECT) {
            String field = parser.currentName();
            parser.nextToken();
            if (PcPartMapper.allowed(category, field)) safe.set(field,
                    json.reader().without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser));
            else parser.skipChildren();
        }
        return safe;
    }
}
