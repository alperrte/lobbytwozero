package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.IcecatCatalogPort.Batch;
import com.ltz.hardware.application.port.IcecatCatalogPort.Entry;
import com.ltz.hardware.domain.enums.ComponentCategory;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Icecat kategori listesi ve ürün dizini (files.index) için akış (StAX) ayrıştırıcısı. DTD ve dış
 * varlık genişletmesi referans dosyalarda da kapalıdır (XXE koruması). Dizin çok büyük olduğu için
 * belleğe alınmaz, akış olarak okunur. Icecat iptal edildiğinden (2026-11-07) şu an main koddan
 * çağrılmaz.
 */
public final class IcecatXmlReader {
    private static final String CATEGORY = "Category";
    /** Dizin satırı sayısı bu değere ulaşınca sayfa dolu sayılır; bellek ve süreyi sınırlar. */
    private static final long MAX_SCANNED_ROWS = 100_000L;
    /** Kategori adı yalnız bu derinliğe kadar okunur; alt kategori adları yok sayılır. */
    private static final int MAX_CATEGORY_DEPTH = 4;
    /** Icecat dil kimliği 1 = İngilizce; kategori adları bu dille eşlenir. */
    private static final String ENGLISH_LANGUAGE_ID = "1";
    private static final String INDEX_ROOT = "files.index";
    /** Icecat ürün kimliği için sayısal biçim ve uzunluk sınırı. */
    private static final String PRODUCT_ID_PATTERN = "\\d{1,20}";

    private IcecatXmlReader() { }

    /** DTD ve dış varlık kapalı XML okuyucu açar (XXE koruması). */
    private static XMLStreamReader open(InputStream input) throws XMLStreamException {
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
        return factory.createXMLStreamReader(input);
    }

    /**
     * Kategori listesinden CPU, anakart, RAM ve depolama kategori kimliklerini bulur; dördü de
     * yoksa hata verir.
     */
    public static Map<String, ComponentCategory> taxonomy(InputStream input) throws XMLStreamException {
        var reader = open(input);
        var result = new HashMap<String, ComponentCategory>();
        String id = null;
        int depth = 0;
        try {
            while (reader.hasNext()) {
                int event = next(reader);
                if (event == XMLStreamConstants.START_ELEMENT) {
                    depth++;
                    id = taxonomyElement(reader, id, depth, result);
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    if (CATEGORY.equals(reader.getLocalName())) id = null;
                    depth--;
                }
            }
        } finally { reader.close(); }
        if (!result.values().containsAll(java.util.List.of(ComponentCategory.CPU, ComponentCategory.MOTHERBOARD,
                ComponentCategory.RAM, ComponentCategory.STORAGE))) {
            throw new XMLStreamException("Kategori eşlemesi eksik");
        }
        return Map.copyOf(result);
    }

    /** Sonraki olayı verir; DTD görülürse reddeder. */
    private static int next(XMLStreamReader reader) throws XMLStreamException {
        int event = reader.next();
        if (event == XMLStreamConstants.DTD) throw new XMLStreamException("DTD kabul edilmez");
        return event;
    }

    /** Kategori kimliğini izler ve İngilizce adı hedef kategoriye eşleyip sonuca yazar. */
    private static String taxonomyElement(XMLStreamReader reader, String id, int depth,
            Map<String, ComponentCategory> result) {
        if (CATEGORY.equals(reader.getLocalName())) id = reader.getAttributeValue(null, "ID");
        if (id != null && "Name".equals(reader.getLocalName())
                && ENGLISH_LANGUAGE_ID.equals(reader.getAttributeValue(null, "langid"))
                && depth <= MAX_CATEGORY_DEPTH) {
            var category = category(reader.getAttributeValue(null, "Value"));
            if (category != null) result.put(id, category);
        }
        return id;
    }

    /** Icecat İngilizce kategori adını hedef kategoriye çevirir; ilgilenilmeyenler null. */
    private static ComponentCategory category(String name) {
        if (name == null) return null;
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "processors" -> ComponentCategory.CPU;
            case "motherboards" -> ComponentCategory.MOTHERBOARD;
            case "memory modules", "memory" -> ComponentCategory.RAM;
            case "internal solid state drives", "solid state drives", "internal ssds", "external ssds",
                    "internal hard drives", "internal hard disk drives", "external hard drives" ->
                    ComponentCategory.STORAGE;
            default -> null;
        };
    }

    /**
     * Dizin dosyasından bir sayfa giriş okur. Oluşturma zamanı {@code previous}'tan farklıysa
     * {@code offset} yok sayılıp baştan başlanır. Yalnız bilinen kategori, "Limited" olmayan ve
     * kalitesi ICECAT/SUPPLIER/REMOVED olan satırlar alınır; sayfa {@code limit} giriş veya
     * 100000 taranan satırda dolar.
     */
    public static Batch index(InputStream input, String previous, long offset, int limit,
            Map<String, ComponentCategory> categories) throws XMLStreamException {
        var reader = open(input);
        var entries = new ArrayList<Entry>();
        String generated = null;
        long row = 0;
        long start = offset;
        try {
            while (reader.hasNext()) {
                int event = next(reader);
                if (event == XMLStreamConstants.START_ELEMENT && INDEX_ROOT.equals(reader.getLocalName())) {
                    generated = generation(reader);
                    if (!generated.equals(previous)) start = 0;
                }
                if (event == XMLStreamConstants.START_ELEMENT && "file".equals(reader.getLocalName())
                        && ++row > start) {
                    appendEntry(reader, categories, row, entries);
                    if (pageFull(entries.size(), limit, row - start)) return new Batch(generated, row, false, entries);
                }
            }
            if (generated == null) throw new XMLStreamException("Dizin üretim zamanı eksik");
            return new Batch(generated, row, true, entries);
        } finally { reader.close(); }
    }

    /** Satır uygunsa girişe çevirip listeye ekler. */
    private static void appendEntry(XMLStreamReader reader, Map<String, ComponentCategory> categories,
            long row, java.util.List<Entry> entries) throws XMLStreamException {
        var entry = indexEntry(reader, categories, row);
        if (entry != null) entries.add(entry);
    }

    /** Dizinin üretim zamanı (14 haneli yyyyMMddHHmmss); değişmesi, kayıtlı ofsetin geçersizleştiği anlamına gelir. */
    private static String generation(XMLStreamReader reader) throws XMLStreamException {
        String value = reader.getAttributeValue(null, "Generated");
        if (value == null || !value.matches("\\d{14}")) {
            throw new XMLStreamException("Dizin üretim zamanı geçersiz");
        }
        return value;
    }

    /** Uygun olmayan satır için null döner; kimliği sayısal olmayan satır hata sayılır. */
    private static Entry indexEntry(XMLStreamReader reader, Map<String, ComponentCategory> categories, long row)
            throws XMLStreamException {
        var category = categories.get(reader.getAttributeValue(null, "Catid"));
        String quality = reader.getAttributeValue(null, "Quality");
        boolean removed = "REMOVED".equals(quality);
        if (category == null || "Yes".equalsIgnoreCase(reader.getAttributeValue(null, "Limited"))
                || !(removed || "ICECAT".equals(quality) || "SUPPLIER".equals(quality))) {
            return null;
        }
        String id = reader.getAttributeValue(null, "Product_ID");
        if (id == null || !id.matches(PRODUCT_ID_PATTERN)) throw new XMLStreamException("Kaynak kimliği geçersiz");
        return new Entry(id, category, timestamp(reader.getAttributeValue(null, "Updated")), removed, row);
    }

    /** Sayfa, istenen giriş sayısına veya tarama sınırına ulaştıysa dolmuştur. */
    private static boolean pageFull(int size, int limit, long scanned) {
        return size >= limit || scanned >= MAX_SCANNED_ROWS;
    }

    /** Icecat zaman damgasını (UTC, yyyyMMddHHmmss) çözer; boşsa null. */
    public static Instant timestamp(String value) {
        if (value == null || value.isBlank()) return null;
        return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMddHHmmss")).toInstant(ZoneOffset.UTC);
    }
}
